package com.mandipulse.core;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Builds the sentence that is read aloud and also shown as text. */
public final class Readback {
    private Readback() {
    }

    public static String of(Deal deal, Totals totals) {
        StringBuilder sb = new StringBuilder();
        for (Totals.Line line : totals.lines) {
            sb.append(quantity(line.quantity)).append(' ').append(line.unit).append(' ').append(line.name)
                    .append(", ").append(money(line.rate)).append(" rupaye ").append(line.unit)
                    .append(", ").append(money(line.amount)).append(" rupaye. ");
        }
        if (totals.discount.signum() > 0) {
            sb.append("Discount ").append(money(totals.discount)).append(" rupaye. ");
        }
        for (Adjustment adjustment : deal.adjustments) {
            if (adjustment.direction == Direction.OWED) {
                sb.append("Pichla ").append(money(adjustment.amount.value)).append(" buyer ko dena baaki. ");
            } else if (adjustment.direction == Direction.PAID) {
                sb.append("Pichla ").append(money(adjustment.amount.value)).append(" buyer de chuka. ");
            }
        }
        sb.append("Kul ").append(money(totals.payable)).append(" rupaye. Theek hai?");
        return sb.toString();
    }

    static String quantity(BigDecimal q) {
        return q.stripTrailingZeros().toPlainString();
    }

    /** 1060.00 -> "1,060"; 26.5 -> "26.50". */
    static String money(BigDecimal v) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        boolean whole = v.stripTrailingZeros().scale() <= 0;
        return new DecimalFormat(whole ? "#,##0" : "#,##0.00", symbols).format(v);
    }
}
