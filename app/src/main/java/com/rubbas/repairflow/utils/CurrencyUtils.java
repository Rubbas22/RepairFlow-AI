package com.rubbas.repairflow.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;

public final class CurrencyUtils {

    private CurrencyUtils() {
    }

    public static final String DEFAULT_CURRENCY = "PKR";

    public static String formatAmount(long amountInPaisa) {

        NumberFormat formatter =
                NumberFormat.getCurrencyInstance(
                        new Locale("en", "PK")
                );

        formatter.setCurrency(
                Currency.getInstance(DEFAULT_CURRENCY)
        );

        formatter.setMinimumFractionDigits(2);
        formatter.setMaximumFractionDigits(2);

        BigDecimal amount =
                BigDecimal.valueOf(amountInPaisa, 2);

        return formatter.format(amount);
    }

    public static long toPaisa(String rupees) {

        BigDecimal amount =
                new BigDecimal(rupees.trim());

        return amount.movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY)
                .longValueExact();
    }

    public static long calculateTotal(
            long unitPriceInPaisa,
            int quantity
    ) {

        if (unitPriceInPaisa < 0 || quantity < 0) {
            throw new IllegalArgumentException(
                    "Price and quantity cannot be negative"
            );
        }

        return Math.multiplyExact(
                unitPriceInPaisa,
                quantity
        );
    }

}