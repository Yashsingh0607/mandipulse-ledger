package com.mandipulse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class DealStoreTest {
    private final DealParser parser = new DealParser();
    private final DealStore store = new DealStore(new Calculator());

    @Test
    void bothRolesConfirmingTheSameVersionConfirmsIt() {
        DealStore.DealView view = store.create(parser.parse("40 kilo pyaaz 26.50 rupaye kilo"));
        assertEquals("WAITING_BOTH", view.current.status);
        view = store.confirm(view.id, 1, Role.BUYER);
        assertEquals("WAITING_SELLER", view.current.status);
        view = store.confirm(view.id, 1, Role.SELLER);
        assertEquals("CONFIRMED", view.current.status);
    }

    @Test
    void anEditCreatesANewVersionAndDropsConfirmations() {
        DealStore.DealView view = store.create(parser.parse("40 kilo pyaaz 26.50 rupaye kilo"));
        store.confirm(view.id, 1, Role.BUYER);
        view = store.confirm(view.id, 1, Role.SELLER);
        assertEquals("CONFIRMED", view.current.status);

        view = store.newVersion(view.id, parser.parse("40 kilo pyaaz 26 rupaye kilo"));
        assertEquals(2, view.currentVersion);
        assertTrue(view.current.confirmations.isEmpty());
        assertEquals("WAITING_BOTH", view.current.status);
        assertEquals("SUPERSEDED", view.history.get(0).status);
        assertEquals(2, view.history.size());
    }

    @Test
    void confirmingAnOldVersionIsRefused() {
        DealStore.DealView view = store.create(parser.parse("40 kilo pyaaz 26.50 rupaye kilo"));
        store.newVersion(view.id, parser.parse("40 kilo pyaaz 26 rupaye kilo"));
        DealException e = assertThrows(DealException.class, () -> store.confirm(view.id, 1, Role.BUYER));
        assertEquals(409, e.status);
    }

    @Test
    void aDifferentExpectedAmountMakesItDisputedWithoutAVerdict() {
        DealStore.DealView view = store.create(parser.parse("40 kilo pyaaz 26.50 rupaye kilo"));
        view = store.mismatch(view.id, 1, Role.BUYER, new BigDecimal("1000"));
        assertEquals("DISPUTED", view.current.status);
        assertEquals(0, new BigDecimal("1000").compareTo(view.current.mismatches.get("BUYER").expectedAmount));
        assertEquals("1060.00", view.current.totals.payable.toPlainString());
    }

    @Test
    void aMismatchEqualToTheRecordIsNotAMismatch() {
        DealStore.DealView view = store.create(parser.parse("40 kilo pyaaz 26.50 rupaye kilo"));
        String id = view.id;
        DealException e = assertThrows(DealException.class,
                () -> store.mismatch(id, 1, Role.SELLER, new BigDecimal("1060")));
        assertEquals(400, e.status);
    }

    @Test
    void confirmingAfterAMismatchClearsThatPartysMismatch() {
        DealStore.DealView view = store.create(parser.parse("40 kilo pyaaz 26.50 rupaye kilo"));
        store.mismatch(view.id, 1, Role.BUYER, new BigDecimal("1000"));
        view = store.confirm(view.id, 1, Role.BUYER);
        assertNotEquals("DISPUTED", view.current.status);
    }

    @Test
    void anInvalidEditIsRefusedAndTheOldVersionStays() {
        DealStore.DealView view = store.create(parser.parse("40 kilo pyaaz 26.50 rupaye kilo"));
        String id = view.id;
        assertThrows(DealException.class, () -> store.newVersion(id, parser.parse("0 kilo pyaaz 26.50 rupaye kilo")));
        assertEquals(1, store.get(id).currentVersion);
    }

    @Test
    void unknownDealIs404() {
        assertEquals(404, assertThrows(DealException.class, () -> store.get("nope")).status);
    }
}
