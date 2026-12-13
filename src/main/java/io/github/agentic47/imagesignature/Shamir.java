package io.github.agentic47.imagesignature;

/**
 * Shamir's secret sharing over GF(17) with threshold 2: a secret pair (s1, s2) is the line y = s1*x + s2, and the
 * share for x is the line's value at x (mod 17). Any two shares with different x give the line back.
 */
final class Shamir {

    static final int MODULUS = 17;
    /** Number of shares per secret. */
    static final int SHARES = 6;
    /** Shares are stored in the alpha channel as {@code ALPHA_BASE + share}, so alpha stays in 238..254. */
    static final int ALPHA_BASE = 238;

    private Shamir() {
    }

    /** The shares for x = 1..6 of the line through (s1, s2). */
    static int[] split(int s1, int s2) {
        int[] shares = new int[SHARES];
        for (int x = 1; x <= SHARES; x++) {
            shares[x - 1] = (s1 * x + s2) % MODULUS;
        }
        return shares;
    }

    /**
     * Rebuilds (s1, s2) from the shares at positions {@code xa} and {@code xb} (1-based, different).
     *
     * @return {@code {s1, s2}}, or {@code null} when the pair cannot be a secret (a value of 16 never occurs, because
     *         both secrets are 4-bit numbers)
     */
    static int[] recover(int xa, int ya, int xb, int yb) {
        int slope = Math.floorMod((yb - ya) * inverse(Math.floorMod(xb - xa, MODULUS)), MODULUS);
        int intercept = Math.floorMod(ya - slope * xa, MODULUS);
        if (slope > 15 || intercept > 15) {
            return null;
        }
        return new int[] {slope, intercept};
    }

    /** Whether an alpha value can be a share. */
    static boolean isShareAlpha(int alpha) {
        return alpha >= ALPHA_BASE && alpha < ALPHA_BASE + MODULUS;
    }

    private static int inverse(int a) {
        for (int b = 1; b < MODULUS; b++) {
            if (a * b % MODULUS == 1) {
                return b;
            }
        }
        throw new ArithmeticException("no inverse of " + a);
    }
}
