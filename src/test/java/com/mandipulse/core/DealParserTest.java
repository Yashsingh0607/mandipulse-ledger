package com.mandipulse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DealParserTest {
    private final DealParser parser = new DealParser();

    private static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    @Test
    void correctionKeepsOldRateAndUsesNewOne() {
        Deal deal = parser.parse(
                "40 kilo pyaaz 28 rupaye kilo ke bhaav se... nahi, 26.50 final... pichle 300 adjust kar dena.");
        Item item = deal.items.get(0);
        assertEquals("pyaaz", item.name);
        assertEquals(0, bd("40").compareTo(item.quantity.value));
        assertEquals(0, bd("26.50").compareTo(item.rate.value));
        assertEquals(1, item.rate.superseded.size());
        assertEquals(0, bd("28").compareTo(item.rate.superseded.get(0)));
        assertFalse(item.rate.uncertain);
    }

    @Test
    void adjustWithoutDirectionIsNeverGuessed() {
        Deal deal = parser.parse("40 kilo pyaaz 26.50 rupaye kilo, pichle 300 adjust kar dena");
        assertEquals(Direction.UNSET, deal.adjustments.get(0).direction);
    }

    @Test
    void directionWordsAreUnderstood() {
        assertEquals(Direction.OWED,
                parser.parse("2 kilo aloo 20 rupaye kilo, pichla 200 baaki hai").adjustments.get(0).direction);
        assertEquals(Direction.PAID,
                parser.parse("2 kilo aloo 20 rupaye kilo, pichle 100 de diye").adjustments.get(0).direction);
        assertEquals(Direction.UNSET,
                parser.parse("2 kilo aloo 20 rupaye kilo, pichla 100 jama").adjustments.get(0).direction);
    }

    @Test
    void paymentOnItsOwnIsABalanceToo() {
        Deal deal = parser.parse("2 kilo aloo 20 rupaye kilo, pichla 100 baaki, 50 mil gaya");
        assertEquals(2, deal.adjustments.size());
        assertEquals(Direction.PAID, deal.adjustments.get(1).direction);
    }

    @Test
    void numberFormats() {
        assertEquals(0, bd("26.50").compareTo(parser.parse("2 kilo aloo 26,50 rupaye kilo").items.get(0).rate.value));
        assertEquals(0, bd("25").compareTo(
                parser.parse("४० kilo pyaaz २५ rupaye kilo").items.get(0).rate.value));
        assertEquals(0, bd("40").compareTo(parser.parse("40kg pyaaz 28 rs").items.get(0).quantity.value));
    }

    @Test
    void colloquialNumbers() {
        assertEquals(0, bd("1.5").compareTo(
                parser.parse("dedh kilo tamatar 40 rupaye kilo").items.get(0).quantity.value));
        assertEquals(0, bd("2.5").compareTo(
                parser.parse("dhai kilo mirch 80 rupaye kilo").items.get(0).quantity.value));
        assertEquals(0, bd("325").compareTo(parser.parse("2 kilo aloo 20 rupaye kilo, pichla sawa teen sau baaki hai")
                .adjustments.get(0).amount.value));
    }

    @Test
    void quantityCorrectionWhenUnitIsSpoken() {
        Item item = parser.parse("40 kilo pyaaz 28 rupaye kilo, nahi 30 kilo").items.get(0);
        assertEquals(0, bd("30").compareTo(item.quantity.value));
        assertEquals(0, bd("28").compareTo(item.rate.value));
    }

    @Test
    void uncertainCorrectionIsMarkedAmberNotGuessedSilently() {
        Deal deal = parser.parse("10 kilo aloo 20 rupaye kilo, 5 kilo lahsun 120 rupaye kilo, nahi 110 final");
        assertTrue(deal.items.get(1).rate.uncertain);
        assertEquals(0, bd("20").compareTo(deal.items.get(0).rate.value));
        assertFalse(deal.warnings.isEmpty());
    }

    @Test
    void correctionWithNothingToCorrectIsReportedNotDropped() {
        Deal deal = parser.parse("nahi 26.50 final");
        assertTrue(deal.items.isEmpty());
        assertFalse(deal.warnings.isEmpty());
    }

    @Test
    void unusableInputKeepsTheTextAndSaysSo() {
        Deal deal = parser.parse("kya haal hai bhai");
        assertTrue(deal.warnings.contains(DealParser.UNUSABLE));
        assertEquals("kya haal hai bhai", deal.rawText);
        assertTrue(parser.parse("").warnings.contains(DealParser.UNUSABLE));
    }
}
