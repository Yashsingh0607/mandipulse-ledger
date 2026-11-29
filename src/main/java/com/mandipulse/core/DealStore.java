package com.mandipulse.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps every version of every deal in memory (lost on restart). Rules:
 * - confirmations and mismatches belong to ONE version;
 * - any edit makes a new version, so earlier confirmations no longer apply;
 * - a mismatch with a different amount makes the version Disputed, with no verdict.
 */
public class DealStore {

    public static final String DISCLAIMER =
            "Yeh record sirf yaad ke liye hai, kanooni saboot nahi. Payment nahi hota.";

    public static class Mismatch {
        public BigDecimal expectedAmount;
        public String at;
    }

    public static class VersionView {
        public int number;
        public String createdAt;
        public Deal deal;
        public Totals totals;
        public String readback;
        /** WAITING_BOTH, WAITING_BUYER, WAITING_SELLER, CONFIRMED, DISPUTED or SUPERSEDED. */
        public String status;
        public Map<String, String> confirmations = new LinkedHashMap<>();
        public Map<String, Mismatch> mismatches = new LinkedHashMap<>();

        void refresh() {
            if (!mismatches.isEmpty()) {
                status = "DISPUTED";
            } else if (confirmations.containsKey("BUYER") && confirmations.containsKey("SELLER")) {
                status = "CONFIRMED";
            } else if (confirmations.containsKey("BUYER")) {
                status = "WAITING_SELLER";
            } else if (confirmations.containsKey("SELLER")) {
                status = "WAITING_BUYER";
            } else {
                status = "WAITING_BOTH";
            }
        }
    }

    public static class VersionSummary {
        public int number;
        public String createdAt;
        public BigDecimal payable;
        public String status;
    }

    public static class DealView {
        public String id;
        public int currentVersion;
        public VersionView current;
        public List<VersionSummary> history = new ArrayList<>();
        public String disclaimer = DISCLAIMER;
    }

    private static final class Rec {
        final String id;
        final List<VersionView> versions = new ArrayList<>();

        Rec(String id) {
            this.id = id;
        }

        VersionView current() {
            return versions.get(versions.size() - 1);
        }
    }

    private final Calculator calculator;
    private final Map<String, Rec> deals = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Rec> eldest) {
            return size() > 1000;
        }
    };

    public DealStore(Calculator calculator) {
        this.calculator = calculator;
    }

    public synchronized DealView create(Deal deal) {
        Totals totals = calculator.calculate(deal);
        Rec rec = new Rec(UUID.randomUUID().toString().substring(0, 8));
        rec.versions.add(makeVersion(1, deal, totals));
        deals.put(rec.id, rec);
        return view(rec);
    }

    /** An edit: validates, stores as the next version and leaves all confirmations behind. */
    public synchronized DealView newVersion(String id, Deal deal) {
        Rec rec = find(id);
        Totals totals = calculator.calculate(deal);
        rec.versions.add(makeVersion(rec.versions.size() + 1, deal, totals));
        return view(rec);
    }

    public synchronized DealView confirm(String id, int version, Role role) {
        Rec rec = find(id);
        VersionView current = currentVersion(rec, version, role);
        current.mismatches.remove(role.name());
        current.confirmations.put(role.name(), Instant.now().toString());
        current.refresh();
        return view(rec);
    }

    public synchronized DealView mismatch(String id, int version, Role role, BigDecimal expected) {
        Rec rec = find(id);
        VersionView current = currentVersion(rec, version, role);
        if (expected == null || expected.signum() < 0) {
            throw new DealException(400, "Apna expected amount likhein.");
        }
        expected = expected.setScale(2, RoundingMode.HALF_UP);
        if (expected.compareTo(current.totals.payable) == 0) {
            throw new DealException(400, "Aapka amount record ke barabar hai. Mismatch nahi, Confirm dabayein.");
        }
        Mismatch mismatch = new Mismatch();
        mismatch.expectedAmount = expected;
        mismatch.at = Instant.now().toString();
        current.confirmations.remove(role.name());
        current.mismatches.put(role.name(), mismatch);
        current.refresh();
        return view(rec);
    }

    public synchronized DealView get(String id) {
        return view(find(id));
    }

    // ---------------------------------------------------------------- internals

    private VersionView makeVersion(int number, Deal deal, Totals totals) {
        VersionView version = new VersionView();
        version.number = number;
        version.createdAt = Instant.now().toString();
        version.deal = deal;
        version.totals = totals;
        version.readback = Readback.of(deal, totals);
        version.refresh();
        return version;
    }

    private Rec find(String id) {
        Rec rec = deals.get(id);
        if (rec == null) {
            throw new DealException(404, "Deal nahi mila.");
        }
        return rec;
    }

    private VersionView currentVersion(Rec rec, int version, Role role) {
        if (role == null) {
            throw new DealException(400, "Role batayein: BUYER ya SELLER.");
        }
        VersionView current = rec.current();
        if (version != current.number) {
            throw new DealException(409, "Yeh purana version (v" + version + ") hai. Naya version v"
                    + current.number + " dekhein.");
        }
        return current;
    }

    private DealView view(Rec rec) {
        DealView view = new DealView();
        view.id = rec.id;
        view.currentVersion = rec.current().number;
        view.current = rec.current();
        for (VersionView v : rec.versions) {
            VersionSummary summary = new VersionSummary();
            summary.number = v.number;
            summary.createdAt = v.createdAt;
            summary.payable = v.totals.payable;
            summary.status = v == rec.current() ? v.status : "SUPERSEDED";
            view.history.add(summary);
        }
        return view;
    }
}
