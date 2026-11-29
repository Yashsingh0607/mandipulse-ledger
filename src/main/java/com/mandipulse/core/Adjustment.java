package com.mandipulse.core;

/** A previous-balance amount ("pichla 300"). Direction must be known before totals exist. */
public class Adjustment {
    public FieldValue amount = new FieldValue();
    public Direction direction = Direction.UNSET;
}
