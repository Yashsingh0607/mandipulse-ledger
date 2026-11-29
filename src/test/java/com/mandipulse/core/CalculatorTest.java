package com.mandipulse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CalculatorTest {
    private final DealParser parser = new DealParser();
    private final Calculator calculator = new Calculator();

    @Test
    void presetA_totalIs1360AfterChoosingOwed() {
        Deal deal = parser.parse(
                "40 kilo pyaaz 28 rupaye kilo ke bhaav se... nahi, 26.50 final... pichle 300 adjust kar dena.");
        assertThrows(DealException.class, () -> calculator.calculate(deal)); // direction still unset
        deal.adjustments.get(0).direction = Direction.OWED;
        Totals totals = calculator.calculate(deal);
        assertEquals("1060.00", totals.goods.toPlainString());
        assertEquals("1360.00", totals.payable.toPlainString());
        assertEquals("40 kilo pyaaz, 26.50 rupaye kilo, 1,060 rupaye. Pichla 300 buyer ko dena baaki. "
                + "Kul 1,360 rupaye. Theek hai?", Readback.of(deal, totals));
    }

    @Test
    void presetA_paidIsDeductedInstead() {
        Deal deal = parser.parse("40 kilo pyaaz 26.50 rupaye kilo, pichle 300 adjust kar dena");
        deal.adjustments.get(0).direction = Direction.PAID;
        assertEquals("760.00", calculator.calculate(deal).payable.toPlainString());
    }

    @Test
    void presetB_is55() {
        Deal deal = parser.parse("dedh kilo tamatar 40 rupaye kilo, 5 rupaye discount.");
        assertEquals("55.00", calculator.calculate(deal).payable.toPlainString());
    }

    @Test
    void presetC_is1000() {
        Deal deal = parser.parse("10 kilo aloo 20 rupaye kilo, 5 kilo lahsun 120 rupaye kilo, pichla 200 baaki hai.");
        Totals totals = calculator.calculate(deal);
        assertEquals("800.00", totals.goods.toPlainString());
        assertEquals("1000.00", totals.payable.toPlainString());
    }

    @Test
    void decimalsStayExact() {
        assertEquals("260.50", calculator.calculate(parser.parse("10 kilo aloo 26.05 rupaye kilo")).goods.toPlainString());
        assertEquals("99.99", calculator.calculate(parser.parse("3 kilo aloo 33.33 rupaye kilo")).goods.toPlainString());
        assertEquals("0.02", calculator.calculate(parser.parse("1.5 kilo aloo 0.01 rupaye kilo")).goods.toPlainString());
    }

    @Test
    void invalidInputIsRejectedWithReasons() {
        DealException zero = assertThrows(DealException.class,
                () -> calculator.calculate(parser.parse("0 kilo aloo 20 rupaye kilo")));
        assertTrue(zero.errors.stream().anyMatch(e -> e.contains("quantity")));
        DealException noRate = assertThrows(DealException.class,
                () -> calculator.calculate(parser.parse("2 kilo aloo")));
        assertTrue(noRate.errors.stream().anyMatch(e -> e.contains("rate")));
        assertThrows(DealException.class,
                () -> calculator.calculate(parser.parse("2 kilo aloo 10 rupaye kilo, 500 rupaye discount")));
    }
}
