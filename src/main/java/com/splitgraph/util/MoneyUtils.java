package com.splitgraph.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * Exact integer-paise monetary conversion and formatting utilities.
 * All internal financial calculations in SplitGraph V2 operate strictly on {@code long} paise
 * (1 INR = 100 paise) to prevent floating-point precision loss.
 */
public final class MoneyUtils {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private MoneyUtils() {
    }

    public static long rupeesToPaise(double rupees) {
        return BigDecimal.valueOf(rupees)
                .multiply(HUNDRED)
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
    }

    public static long bigDecimalToPaise(BigDecimal rupees) {
        if (rupees == null) {
            return 0L;
        }
        return rupees.multiply(HUNDRED)
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
    }

    public static double paiseToRupees(long paise) {
        return BigDecimal.valueOf(paise, 2).doubleValue();
    }

    public static String paiseToDecimalString(long paise) {
        return String.format(Locale.US, "%.2f", paise / 100.0);
    }

    public static String formatInr(long paise) {
        if (paise < 0) {
            return "-₹" + paiseToDecimalString(-paise);
        }
        return "₹" + paiseToDecimalString(paise);
    }
}
