package io.github.agentic47.imagesignature;

import java.util.ArrayList;
import java.util.List;

/**
 * Signs a black-and-white image, checks it, and repairs it. Based on the scheme in "Secret sharing based
 * watermarking for authentication and self-recovery of document images" (IEEE, 2011), as first coded in 2014.
 *
 * <p>The signature is invisible: it is a set of Shamir shares in the alpha channel (238..254). Checking recomputes,
 * for every block, the shares its pixels should have and compares all six with what is stored. Repair collects the
 * shares of a damaged block that still look valid and keeps the secret most of them agree on.
 */
public final class ImageSignature {

    private ImageSignature() {
    }

    /** One block's place in the image. */
    public record Block(int bx, int by) {
    }

    /** What {@link #verify} found. */
    public record Report(int blocks, List<Block> damaged) {
        public boolean authentic() {
            return damaged.isEmpty();
        }
    }

    /**
     * What {@link #repair} did: blocks whose pixels were rebuilt, blocks whose pixels were fine but whose hidden shares
     * were damaged and re-written, and blocks that could not be recovered.
     */
    public record Repair(Signed image, List<Block> repaired, List<Block> healed, List<Block> lost) {
        /** Whether every damaged block was rebuilt. */
        public boolean complete() {
            return lost.isEmpty();
        }
    }

    // ---- sign -------------------------------------------------------------------------------------------------

    /** Signs the image, padding it with white on the right and bottom to whole 3x2 blocks. */
    public static Signed sign(Bits input) {
        Bits bits = input.padded().copy();
        if (bits.height() < 4) {
            throw new IllegalArgumentException("the image needs at least 4 rows to hide the backups");
        }
        int[] alpha = new int[bits.px().length];
        java.util.Arrays.fill(alpha, 255);
        Signed signed = new Signed(bits, alpha);
        for (int by = 0; by < Layout.blocksDown(bits.height()); by++) {
            for (int bx = 0; bx < Layout.blocksAcross(bits.width()); bx++) {
                writeShares(signed, bx, by, secretOf(bits, bx, by));
            }
        }
        return signed;
    }

    // ---- verify -----------------------------------------------------------------------------------------------

    /** Lists every block whose pixels or shares do not match the signature. */
    public static Report verify(Signed signed) {
        requireWholeBlocks(signed.bits());
        List<Block> damaged = new ArrayList<>();
        int across = Layout.blocksAcross(signed.bits().width());
        int down = Layout.blocksDown(signed.bits().height());
        for (int by = 0; by < down; by++) {
            for (int bx = 0; bx < across; bx++) {
                if (!sharesMatch(signed, bx, by, secretOf(signed.bits(), bx, by))) {
                    damaged.add(new Block(bx, by));
                }
            }
        }
        return new Report(across * down, damaged);
    }

    // ---- repair -----------------------------------------------------------------------------------------------

    /**
     * Rebuilds every damaged block it can, and re-writes the shares of the blocks it touched. A block is rebuilt when
     * at least two of its six shares are still valid and agree; otherwise it is reported as lost and left alone.
     */
    public static Repair repair(Signed damagedImage) {
        requireWholeBlocks(damagedImage.bits());
        Signed out = damagedImage.copy();
        int width = out.bits().width();
        int across = Layout.blocksAcross(width);
        int down = Layout.blocksDown(out.bits().height());
        List<Block> repaired = new ArrayList<>();
        List<Block> healed = new ArrayList<>();
        List<Block> lost = new ArrayList<>();
        for (int by = 0; by < down; by++) {
            for (int bx = 0; bx < across; bx++) {
                int[] current = secretOf(out.bits(), bx, by);
                if (sharesMatch(damagedImage, bx, by, current)) {
                    continue;
                }
                // Read the shares from the untouched input, so earlier repairs cannot change what later blocks see.
                int[] secret = recoverSecret(damagedImage, bx, by, current);
                if (secret == null) {
                    lost.add(new Block(bx, by));
                    continue;
                }
                if (java.util.Arrays.equals(secret, current)) {
                    healed.add(new Block(bx, by));
                } else {
                    writePixels(out.bits(), bx, by, secret);
                    repaired.add(new Block(bx, by));
                }
            }
        }
        // Shares are written last for the same reason: all reads above came from the damaged input.
        for (List<Block> blocks : List.of(repaired, healed)) {
            for (Block b : blocks) {
                writeShares(out, b.bx(), b.by(), secretOf(out.bits(), b.bx(), b.by()));
            }
        }
        return new Repair(out, repaired, healed, lost);
    }

    // ---- the secret of a block --------------------------------------------------------------------------------

    /**
     * {s1, s2} of a block: s1 = a1 a2 p1 p2 and s2 = p3 p4 p5 p6 as 4-bit numbers, with a1 = p1^p2^p3 and
     * a2 = p4^p5^p6 as parity bits.
     */
    static int[] secretOf(Bits bits, int bx, int by) {
        int[] p = new int[6];
        for (int k = 0; k < 6; k++) {
            p[k] = bits.px()[Layout.pixel(bits.width(), bx, by, k)];
        }
        int a1 = p[0] ^ p[1] ^ p[2];
        int a2 = p[3] ^ p[4] ^ p[5];
        return new int[] {a1 * 8 + a2 * 4 + p[0] * 2 + p[1], p[2] * 8 + p[3] * 4 + p[4] * 2 + p[5]};
    }

    /** Whether a secret is internally consistent (its parity bits agree with its pixel bits). */
    private static boolean consistent(int[] secret) {
        int s1 = secret[0];
        int s2 = secret[1];
        int a1 = s1 >> 3 & 1;
        int a2 = s1 >> 2 & 1;
        int p1 = s1 >> 1 & 1;
        int p2 = s1 & 1;
        int p3 = s2 >> 3 & 1;
        int p4 = s2 >> 2 & 1;
        int p5 = s2 >> 1 & 1;
        int p6 = s2 & 1;
        return a1 == (p1 ^ p2 ^ p3) && a2 == (p4 ^ p5 ^ p6);
    }

    private static void writePixels(Bits bits, int bx, int by, int[] secret) {
        int s1 = secret[0];
        int s2 = secret[1];
        int[] p = {s1 >> 1 & 1, s1 & 1, s2 >> 3 & 1, s2 >> 2 & 1, s2 >> 1 & 1, s2 & 1};
        for (int k = 0; k < 6; k++) {
            bits.px()[Layout.pixel(bits.width(), bx, by, k)] = (byte) p[k];
        }
    }

    private static void writeShares(Signed signed, int bx, int by, int[] secret) {
        int[] shares = Shamir.split(secret[0], secret[1]);
        Bits bits = signed.bits();
        for (int k = 0; k < Shamir.SHARES; k++) {
            signed.alpha()[Layout.host(bits.width(), bits.height(), bx, by, k)] = Shamir.ALPHA_BASE + shares[k];
        }
    }

    private static boolean sharesMatch(Signed signed, int bx, int by, int[] secret) {
        int[] expected = Shamir.split(secret[0], secret[1]);
        Bits bits = signed.bits();
        for (int k = 0; k < Shamir.SHARES; k++) {
            int stored = signed.alpha()[Layout.host(bits.width(), bits.height(), bx, by, k)];
            if (stored != Shamir.ALPHA_BASE + expected[k]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Votes on a damaged block's secret. Candidates: every consistent secret that two valid shares agree on, and the
     * block's present pixels. A candidate's score is how many valid shares lie on its line (the present pixels add a
     * half, to break exact ties). The winner needs two shares behind it and must be strictly ahead.
     *
     * @return the winning secret, or {@code null} if the block is lost
     */
    private static int[] recoverSecret(Signed signed, int bx, int by, int[] current) {
        Bits bits = signed.bits();
        int[] x = new int[Shamir.SHARES];
        int[] y = new int[Shamir.SHARES];
        int n = 0;
        for (int k = 0; k < Shamir.SHARES; k++) {
            int alpha = signed.alpha()[Layout.host(bits.width(), bits.height(), bx, by, k)];
            if (Shamir.isShareAlpha(alpha)) {
                x[n] = k + 1;
                y[n] = alpha - Shamir.ALPHA_BASE;
                n++;
            }
        }
        int[] best = null;
        double bestScore = 0;
        boolean tie = false;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                int[] candidate = Shamir.recover(x[i], y[i], x[j], y[j]);
                if (candidate == null || !consistent(candidate)) {
                    continue;
                }
                int support = 0;
                for (int m = 0; m < n; m++) {
                    if ((candidate[0] * x[m] + candidate[1]) % Shamir.MODULUS == y[m]) {
                        support++;
                    }
                }
                double score = support + (candidate[0] == current[0] && candidate[1] == current[1] ? 0.5 : 0);
                if (best != null && candidate[0] == best[0] && candidate[1] == best[1]) {
                    continue;
                }
                if (score > bestScore) {
                    best = candidate;
                    bestScore = score;
                    tie = false;
                } else if (score == bestScore) {
                    tie = true;
                }
            }
        }
        return best == null || tie ? null : best;
    }

    private static void requireWholeBlocks(Bits bits) {
        if (bits.width() % Layout.BLOCK_W != 0 || bits.height() % Layout.BLOCK_H != 0) {
            throw new IllegalArgumentException("not a signed image: its size is not a whole number of 3x2 blocks");
        }
    }
}
