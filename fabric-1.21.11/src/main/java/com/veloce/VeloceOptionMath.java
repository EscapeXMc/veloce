package com.veloce;

import java.util.Locale;

/**
 * Log2 mapping helpers shared by the Cloth Config screen and the built-in
 * fallback screen. Both size options are stored as ordinary integers in
 * {@code veloce.json}, but the UIs expose them as power-of-two steps so a
 * slider with 11 positions covers 64 KiB through 64 MiB.
 */
public final class VeloceOptionMath {

    public static final int RING_MIN_EXP = 6;   // 64 KiB
    public static final int RING_MAX_EXP = 16;  // 65,536 KiB
    public static final int RING_DEFAULT_EXP = 10; // 1,024 KiB

    public static final int POOL_MIN_EXP = 8;   // 256 particles
    public static final int POOL_MAX_EXP = 16;  // 65,536 particles
    public static final int POOL_DEFAULT_EXP = 12; // 4,096 particles

    private VeloceOptionMath() {
    }

    /** Returns the exponent in {@code [minExp, maxExp]} whose power of two is closest to {@code value}. */
    public static int nearestExponent(int value, int minExp, int maxExp) {
        int bestExp = minExp;
        long bestDiff = Long.MAX_VALUE;
        for (int exp = minExp; exp <= maxExp; exp++) {
            long candidate = 1L << exp;
            long diff = Math.abs(candidate - (long) value);
            if (diff < bestDiff) {
                bestDiff = diff;
                bestExp = exp;
            }
        }
        return bestExp;
    }

    public static int valueForExponent(int exp) {
        return 1 << exp;
    }

    public static String formatInt(int value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
