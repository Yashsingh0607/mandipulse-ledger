package com.mandipulse.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * A number that can be corrected. Old values are kept in {@code superseded}
 * so a correction is never silently thrown away.
 */
public class FieldValue {
    public BigDecimal value;
    public List<BigDecimal> superseded = new ArrayList<>();
    /** true when the parser was not sure this value is right (shown amber). */
    public boolean uncertain;

    public boolean hasValue() {
        return value != null;
    }

    /** Set a new value; if it replaces a different earlier value, keep the earlier one. */
    public void assign(BigDecimal newValue, boolean isUncertain) {
        if (value != null && newValue != null && value.compareTo(newValue) != 0) {
            superseded.add(value);
        }
        value = newValue;
        uncertain = isUncertain;
    }
}
