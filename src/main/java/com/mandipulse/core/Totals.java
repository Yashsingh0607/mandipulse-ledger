package com.mandipulse.core;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Result of the exact calculation. Every amount has scale 2. */
public class Totals {
    public static class Line {
        public String name;
        public String unit;
        public BigDecimal quantity;
        public BigDecimal rate;
        public BigDecimal amount;
    }

    public List<Line> lines = new ArrayList<>();
    public BigDecimal goods = BigDecimal.ZERO;
    public BigDecimal discount = BigDecimal.ZERO;
    /** Sum of earlier balances the buyer still owes (added). */
    public BigDecimal owed = BigDecimal.ZERO;
    /** Sum of earlier amounts the buyer already paid (deducted). */
    public BigDecimal paid = BigDecimal.ZERO;
    public BigDecimal payable = BigDecimal.ZERO;
}
