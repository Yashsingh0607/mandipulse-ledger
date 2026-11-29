package com.mandipulse.core;

import java.util.ArrayList;
import java.util.List;

/** What the vendor said, as structured fields. Totals are NOT stored here. */
public class Deal {
    /** The original dictated text, never modified. */
    public String rawText = "";
    public List<Item> items = new ArrayList<>();
    public FieldValue discount = new FieldValue();
    public List<Adjustment> adjustments = new ArrayList<>();
    public List<String> warnings = new ArrayList<>();
}
