package com.mandipulse.core;

/** Which way a "pichla" amount moves the buyer's payable. */
public enum Direction {
    /** Not known yet. The vendor must choose; the app never guesses. */
    UNSET,
    /** Buyer still owes this money: it is added to the payable. */
    OWED,
    /** Buyer already paid this money: it is deducted from the payable. */
    PAID
}
