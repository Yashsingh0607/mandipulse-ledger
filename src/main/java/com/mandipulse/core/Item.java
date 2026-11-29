package com.mandipulse.core;

public class Item {
    public String name = "";
    /** Spoken unit, e.g. kilo, litre, dozen, piece, packet. */
    public String unit = "kilo";
    public FieldValue quantity = new FieldValue();
    public FieldValue rate = new FieldValue();
}
