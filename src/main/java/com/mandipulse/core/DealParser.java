package com.mandipulse.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Rules-first Hinglish parser. No AI and no network: the same text always gives the same result.
 * It only extracts fields. It never calculates money and never guesses a balance direction.
 */
public final class DealParser {

    public static final String UNUSABLE = "Samajh nahi aaya, dobara boliye";

    private static final Pattern SPLIT =
            Pattern.compile("\\s*(?:\\.{2,}|…|[,;|]|\\.(?=\\s|$)|\\baur\\b)\\s*");
    private static final Pattern OWED =
            Pattern.compile("\\b(baaki|bakaya|udhaar|udhar|dena hai|dena h)\\b");
    private static final Pattern PAID = Pattern.compile(
            "\\b(de (diya|diye|chuka|chuke)|mil (gaya|gaye|chuka|chuke)|mila|mile|paid|diya|diye)\\b");

    private static final Map<String, BigDecimal> FRACTIONS = Map.of(
            "dedh", bd("1.5"), "derh", bd("1.5"), "dhai", bd("2.5"), "dhaai", bd("2.5"),
            "aadha", bd("0.5"), "adha", bd("0.5"));
    private static final Map<String, BigDecimal> FRACTION_PREFIX = Map.of(
            "sawa", bd("0.25"), "paune", bd("-0.25"), "saade", bd("0.5"));
    private static final Map<String, BigDecimal> MULTIPLIERS = Map.of(
            "sau", bd("100"), "hazaar", bd("1000"), "hazar", bd("1000"));
    private static final Map<String, Integer> SMALL = Map.ofEntries(
            Map.entry("ek", 1), Map.entry("do", 2), Map.entry("teen", 3), Map.entry("char", 4),
            Map.entry("chaar", 4), Map.entry("paanch", 5), Map.entry("panch", 5), Map.entry("chhe", 6),
            Map.entry("chhah", 6), Map.entry("saat", 7), Map.entry("aath", 8), Map.entry("nau", 9),
            Map.entry("das", 10));
    /** A small number word ("do") only counts as a number when one of these follows it. */
    private static final Set<String> AFTER_SMALL = Set.of(
            "sau", "hazaar", "hazar", "kilo", "kg", "gram", "gm", "litre", "liter", "dozen", "darjan",
            "packet", "piece", "pcs");
    private static final Map<String, String> UNITS = Map.ofEntries(
            Map.entry("kilo", "kilo"), Map.entry("kg", "kilo"), Map.entry("kilogram", "kilo"),
            Map.entry("gram", "gram"), Map.entry("gm", "gram"), Map.entry("gms", "gram"),
            Map.entry("litre", "litre"), Map.entry("liter", "litre"), Map.entry("ltr", "litre"),
            Map.entry("dozen", "dozen"), Map.entry("darjan", "dozen"),
            Map.entry("piece", "piece"), Map.entry("pcs", "piece"), Map.entry("nag", "piece"),
            Map.entry("packet", "packet"), Map.entry("pkt", "packet"));

    private static final Set<String> MARKERS = Set.of(
            "nahi", "nahin", "nhi", "nai", "matlab", "galat", "sorry", "arre", "arey");
    private static final Set<String> DISCOUNT = Set.of("discount", "chhoot", "chhut", "chut", "rebate");
    private static final Set<String> BALANCE = Set.of(
            "pichla", "pichle", "pichli", "purana", "purane", "udhaar", "udhar", "baaki", "bakaya",
            "adjust", "balance", "advance");
    private static final Set<String> RATE_WORDS = Set.of(
            "rupaye", "rs", "rupees", "rupiya", "rupaiye", "rate", "bhaav", "bhav", "per");
    private static final Set<String> FILLER = Set.of(
            "ka", "ke", "ki", "ko", "se", "ek", "rupaye", "rs", "rupees", "rupiya", "rupaiye", "per",
            "bhaav", "bhav", "rate", "final", "karo", "kar", "de", "dena", "hai", "ho", "tha", "the",
            "wala", "wali", "wale", "aur");

    private record Tok(String w, BigDecimal n) {
        boolean isNum() {
            return n != null;
        }
    }

    private static final class State {
        final Deal deal;
        boolean pending;
        int lastItem = -1;
        String lastField = "RATE";

        State(Deal deal) {
            this.deal = deal;
        }
    }

    private static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    public Deal parse(String raw) {
        Deal deal = new Deal();
        deal.rawText = raw == null ? "" : raw;
        if (deal.rawText.isBlank()) {
            deal.warnings.add(UNUSABLE);
            return deal;
        }
        State st = new State(deal);
        for (String clause : SPLIT.split(normalize(deal.rawText))) {
            if (!clause.isBlank()) {
                handle(clause.trim(), st);
            }
        }
        if (deal.items.isEmpty() && deal.adjustments.isEmpty() && !deal.discount.hasValue()) {
            deal.warnings.add(0, UNUSABLE);
        }
        return deal;
    }

    // ---------------------------------------------------------------- text preparation

    static String normalize(String raw) {
        StringBuilder sb = new StringBuilder();
        for (char c : raw.toLowerCase(java.util.Locale.ROOT).toCharArray()) {
            if (c >= '०' && c <= '९') {
                sb.append((char) ('0' + (c - '०')));
            } else if (c == '₹') {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        String s = sb.toString().replaceAll("\\brs\\.", "rs ");
        s = s.replaceAll("(\\d),(\\d{3})(?!\\d)", "$1$2");      // 1,060 -> 1060
        s = s.replaceAll("(\\d),(\\d{1,2})(?!\\d)", "$1.$2");   // 26,50 -> 26.50
        s = s.replaceAll("(?<=\\d)(?=[a-z])", " ");             // 40kg -> 40 kg
        return s;
    }

    private List<Tok> tokenize(String clause) {
        String[] raw = clause.split("\\s+");
        List<Tok> first = new ArrayList<>();
        for (int i = 0; i < raw.length; i++) {
            String w = raw[i].replaceAll("[^a-z0-9.]", "").replaceAll("\\.+$", "");
            if (w.isEmpty()) {
                continue;
            }
            if (w.matches("\\d+(\\.\\d+)?")) {
                first.add(new Tok(w, new BigDecimal(w)));
                continue;
            }
            w = w.replace(".", "");
            if (w.isEmpty()) {
                continue;
            }
            if (FRACTIONS.containsKey(w)) {
                first.add(new Tok(w, FRACTIONS.get(w)));
                continue;
            }
            Integer small = SMALL.get(w);
            if (small != null && i + 1 < raw.length
                    && AFTER_SMALL.contains(raw[i + 1].replaceAll("[^a-z]", ""))) {
                first.add(new Tok(w, BigDecimal.valueOf(small)));
                continue;
            }
            first.add(new Tok(w, null));
        }
        // sawa / paune / saade apply to the next number: "sawa teen" = 3.25
        List<Tok> second = new ArrayList<>();
        for (int i = 0; i < first.size(); i++) {
            Tok t = first.get(i);
            BigDecimal delta = t.isNum() ? null : FRACTION_PREFIX.get(t.w());
            if (delta != null && i + 1 < first.size()) {
                Tok next = first.get(i + 1);
                if (next.isNum()) {
                    second.add(new Tok(t.w(), next.n().add(delta)));
                    i++;
                    continue;
                }
                if (MULTIPLIERS.containsKey(next.w())) {
                    second.add(new Tok(t.w(), BigDecimal.ONE.add(delta)));
                    continue;
                }
            }
            second.add(t);
        }
        // sau / hazaar multiply the number before them: "teen sau" = 300, "sau" alone = 100
        List<Tok> third = new ArrayList<>();
        for (Tok t : second) {
            BigDecimal multiplier = t.isNum() ? null : MULTIPLIERS.get(t.w());
            if (multiplier == null) {
                third.add(t);
            } else if (!third.isEmpty() && third.get(third.size() - 1).isNum()) {
                Tok previous = third.remove(third.size() - 1);
                third.add(new Tok(previous.w(), previous.n().multiply(multiplier)));
            } else {
                third.add(new Tok(t.w(), multiplier));
            }
        }
        return third;
    }

    // ---------------------------------------------------------------- clause handling

    private void handle(String clause, State st) {
        boolean marker = false;
        List<Tok> toks = new ArrayList<>();
        for (Tok t : tokenize(clause)) {
            if (!t.isNum() && MARKERS.contains(t.w())) {
                marker = true;
            } else {
                toks.add(t);
            }
        }
        boolean hasNumber = toks.stream().anyMatch(Tok::isNum);
        if (!hasNumber) {
            if (marker) {
                st.pending = true;
            } else {
                warnUnknown(toks, clause, st);
            }
            return;
        }
        if (marker) {
            st.pending = true;
        }
        Set<String> words = new HashSet<>();
        for (Tok t : toks) {
            if (!t.isNum()) {
                words.add(t.w());
            }
        }
        String text = joinWords(toks);
        boolean finalWord = words.contains("final");

        int unitAt = quantityUnitIndex(toks);
        // "50 mil gaya" has no "pichla" but is clearly a balance, as long as no quantity is spoken
        boolean directionOnly = unitAt < 0 && (OWED.matcher(text).find() || PAID.matcher(text).find());

        if (intersects(words, DISCOUNT)) {
            st.deal.discount.assign(firstNumber(toks), false);
        } else if (intersects(words, BALANCE) || directionOnly) {
            balance(toks, text, st);
        } else {
            if (unitAt >= 0 && !st.pending) {
                items(toks, st);
            } else if (unitAt >= 0) {
                String name = nameAfter(toks, unitAt + 2);
                if (!name.isBlank() && findItem(st, text) < 0) {
                    st.deal.warnings.add("Naya item maana gaya: " + name
                            + ". Agar sudhaar tha to fields theek karein.");
                    items(toks, st);
                } else {
                    correction(toks, unitAt, words, text, st);
                }
            } else if (st.pending || finalWord) {
                correction(toks, -1, words, text, st);
            } else {
                fillRate(toks, st, clause);
            }
        }
        st.pending = false;
    }

    private void items(List<Tok> t, State st) {
        Item current = null;
        boolean naming = false;
        for (int i = 0; i < t.size(); i++) {
            Tok k = t.get(i);
            if (k.isNum()) {
                boolean unitNext = i + 1 < t.size() && !t.get(i + 1).isNum()
                        && UNITS.containsKey(t.get(i + 1).w());
                if (unitNext && (current == null || current.rate.hasValue())) {
                    current = newItem(k.n(), UNITS.get(t.get(i + 1).w()), st);
                    st.deal.items.add(current);
                    st.lastItem = st.deal.items.size() - 1;
                    st.lastField = "QUANTITY";
                    naming = true;
                    i++;
                } else if (current != null && !current.rate.hasValue()) {
                    current.rate.assign(k.n(), false);
                    st.lastField = "RATE";
                    naming = false;
                } else {
                    st.deal.warnings.add("Ye number samajh nahi aaya: " + k.n().toPlainString());
                }
            } else if (naming && current != null && !FILLER.contains(k.w()) && !UNITS.containsKey(k.w())) {
                current.name = current.name.isEmpty() ? k.w() : current.name + " " + k.w();
            }
        }
    }

    private Item newItem(BigDecimal quantity, String unit, State st) {
        Item item = new Item();
        if ("gram".equals(unit)) {
            item.quantity.assign(quantity.movePointLeft(3), true);
            item.unit = "kilo";
            st.deal.warnings.add("Gram ko kilo me badla gaya. Quantity check karein.");
        } else {
            item.quantity.assign(quantity, false);
            item.unit = unit;
        }
        return item;
    }

    private void correction(List<Tok> t, int unitAt, Set<String> words, String text, State st) {
        Deal deal = st.deal;
        if (words.contains("total") || words.contains("kul")) {
            deal.warnings.add("Total seedha badalna supported nahi hai. Rate ya quantity badlein.");
            return;
        }
        int named = findItem(st, text);
        int index = named >= 0 ? named : st.lastItem;
        if (index < 0) {
            deal.warnings.add("Sudharne ke liye pehle koi item bolna zaroori hai.");
            return;
        }
        Item item = deal.items.get(index);
        boolean explicit = intersects(words, RATE_WORDS);
        BigDecimal value;
        boolean quantity;
        if (unitAt >= 0) {
            value = t.get(unitAt).n();
            String unit = UNITS.get(t.get(unitAt + 1).w());
            if ("gram".equals(unit)) {
                value = value.movePointLeft(3);
                unit = "kilo";
            }
            item.unit = unit;
            quantity = true;
            explicit = true;
        } else {
            value = firstNumber(t);
            quantity = !explicit && "QUANTITY".equals(st.lastField);
        }
        boolean uncertain = (!explicit && quantity) || (named < 0 && deal.items.size() > 1);
        (quantity ? item.quantity : item.rate).assign(value, uncertain);
        st.lastItem = index;
        st.lastField = quantity ? "QUANTITY" : "RATE";
        if (uncertain) {
            deal.warnings.add("Sudhaar " + (quantity ? "quantity" : "rate") + " par lagaya gaya ("
                    + item.name + "). Check karein.");
        }
    }

    private void fillRate(List<Tok> t, State st, String clause) {
        if (st.lastItem >= 0) {
            Item item = st.deal.items.get(st.lastItem);
            if (!item.rate.hasValue()) {
                item.rate.assign(firstNumber(t), false);
                st.lastField = "RATE";
                return;
            }
        }
        st.deal.warnings.add("Ye samajh nahi aaya: " + clause);
    }

    private void balance(List<Tok> t, String text, State st) {
        BigDecimal amount = firstNumber(t);
        Direction direction = direction(text);
        List<Adjustment> list = st.deal.adjustments;
        if (st.pending && !list.isEmpty()) {
            Adjustment last = list.get(list.size() - 1);
            last.amount.assign(amount, false);
            if (direction != Direction.UNSET) {
                last.direction = direction;
            }
        } else {
            Adjustment adjustment = new Adjustment();
            adjustment.amount.assign(amount, false);
            adjustment.direction = direction;
            list.add(adjustment);
        }
    }

    private static Direction direction(String text) {
        boolean owed = OWED.matcher(text).find();
        boolean paid = PAID.matcher(text).find();
        if (owed == paid) {
            return Direction.UNSET;
        }
        return owed ? Direction.OWED : Direction.PAID;
    }

    private void warnUnknown(List<Tok> t, String clause, State st) {
        for (Tok k : t) {
            if (!FILLER.contains(k.w())) {
                st.deal.warnings.add("Ye samajh nahi aaya: " + clause);
                return;
            }
        }
    }

    // ---------------------------------------------------------------- small helpers

    /** Index of a number that is directly followed by a unit word, or -1. */
    private static int quantityUnitIndex(List<Tok> t) {
        for (int i = 0; i + 1 < t.size(); i++) {
            if (t.get(i).isNum() && !t.get(i + 1).isNum() && UNITS.containsKey(t.get(i + 1).w())) {
                return i;
            }
        }
        return -1;
    }

    private static String nameAfter(List<Tok> t, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < t.size(); i++) {
            Tok k = t.get(i);
            if (k.isNum()) {
                break;
            }
            if (!FILLER.contains(k.w()) && !UNITS.containsKey(k.w())) {
                sb.append(sb.length() == 0 ? "" : " ").append(k.w());
            }
        }
        return sb.toString();
    }

    private static int findItem(State st, String text) {
        for (int i = 0; i < st.deal.items.size(); i++) {
            String name = st.deal.items.get(i).name;
            if (!name.isEmpty() && text.contains(name)) {
                return i;
            }
        }
        return -1;
    }

    private static BigDecimal firstNumber(List<Tok> t) {
        for (Tok k : t) {
            if (k.isNum()) {
                return k.n();
            }
        }
        return null;
    }

    private static String joinWords(List<Tok> t) {
        StringBuilder sb = new StringBuilder();
        for (Tok k : t) {
            if (!k.isNum()) {
                sb.append(sb.length() == 0 ? "" : " ").append(k.w());
            }
        }
        return sb.toString();
    }

    private static boolean intersects(Set<String> a, Set<String> b) {
        for (String s : a) {
            if (b.contains(s)) {
                return true;
            }
        }
        return false;
    }
}
