package com.mandipulse.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * The only place money is calculated. Plain BigDecimal code: no AI, no floating point.
 *
 * goods   = sum of (quantity x final rate)
 * payable = goods - discount + amounts the buyer still owes - amounts the buyer already paid
 */
public class Calculator {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    public Totals calculate(Deal deal) {
        List<String> errors = new ArrayList<>();
        Totals totals = new Totals();
        List<Item> items = deal == null || deal.items == null ? List.of() : deal.items;

        if (items.isEmpty()) {
            errors.add("Koi item nahi mila. Kam se kam ek item chahiye.");
        }

        BigDecimal goods = ZERO;
        int number = 0;
        for (Item item : items) {
            number++;
            String label = "Item " + number;
            if (item == null) {
                errors.add(label + ": khaali hai");
                continue;
            }
            if (item.name == null || item.name.isBlank()) {
                errors.add(label + ": naam likhein");
            }
            BigDecimal quantity = value(item.quantity);
            BigDecimal rate = value(item.rate);
            if (quantity == null || quantity.signum() <= 0) {
                errors.add(label + ": quantity zaroori hai (0 se zyada)");
            }
            if (rate == null || rate.signum() <= 0) {
                errors.add(label + ": rate zaroori hai (0 se zyada)");
            }
            if (quantity != null && quantity.signum() > 0 && rate != null && rate.signum() > 0) {
                Totals.Line line = new Totals.Line();
                line.name = item.name;
                line.unit = item.unit;
                line.quantity = quantity;
                line.rate = rate;
                line.amount = quantity.multiply(rate).setScale(2, RoundingMode.HALF_UP);
                totals.lines.add(line);
                goods = goods.add(line.amount);
            }
        }

        BigDecimal discount = deal == null ? null : value(deal.discount);
        if (discount == null) {
            discount = ZERO;
        } else if (discount.signum() < 0) {
            errors.add("Discount negative nahi ho sakta");
        }

        BigDecimal owed = ZERO;
        BigDecimal paid = ZERO;
        int adjustmentNumber = 0;
        List<Adjustment> adjustments = deal == null || deal.adjustments == null ? List.of() : deal.adjustments;
        for (Adjustment adjustment : adjustments) {
            adjustmentNumber++;
            String label = "Pichla hisaab " + adjustmentNumber;
            BigDecimal amount = adjustment == null ? null : value(adjustment.amount);
            if (amount == null || amount.signum() <= 0) {
                errors.add(label + ": amount zaroori hai (0 se zyada)");
                continue;
            }
            if (adjustment.direction == null || adjustment.direction == Direction.UNSET) {
                errors.add(label + ": batayein Rs " + amount.toPlainString()
                        + " buyer ko dena baaki hai, ya buyer de chuka hai");
                continue;
            }
            amount = amount.setScale(2, RoundingMode.HALF_UP);
            if (adjustment.direction == Direction.OWED) {
                owed = owed.add(amount);
            } else {
                paid = paid.add(amount);
            }
        }

        if (errors.isEmpty() && discount.compareTo(goods) > 0) {
            errors.add("Discount total se zyada nahi ho sakta");
        }
        if (!errors.isEmpty()) {
            throw new DealException(400, errors);
        }

        discount = discount.setScale(2, RoundingMode.HALF_UP);
        totals.goods = goods;
        totals.discount = discount;
        totals.owed = owed;
        totals.paid = paid;
        totals.payable = goods.subtract(discount).add(owed).subtract(paid).setScale(2, RoundingMode.HALF_UP);
        return totals;
    }

    private static BigDecimal value(FieldValue field) {
        return field == null ? null : field.value;
    }
}
