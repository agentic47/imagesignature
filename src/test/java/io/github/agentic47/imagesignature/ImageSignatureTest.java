package io.github.agentic47.imagesignature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ImageSignatureTest {

    @Test
    void shamirRecoversEveryPairOfShares() {
        for (int s1 = 0; s1 < 16; s1++) {
            for (int s2 = 0; s2 < 16; s2++) {
                int[] shares = Shamir.split(s1, s2);
                for (int a = 1; a <= 6; a++) {
                    for (int b = a + 1; b <= 6; b++) {
                        assertEquals(List.of(s1, s2),
                                List.of(Shamir.recover(a, shares[a - 1], b, shares[b - 1])[0],
                                        Shamir.recover(a, shares[a - 1], b, shares[b - 1])[1]));
                    }
                }
            }
        }
    }

    @Test
    void everyPixelHostsExactlyOneShare() {
        for (int[] size : new int[][] {{9, 4}, {30, 20}, {33, 22}, {6, 14}}) {
            boolean[] used = new boolean[size[0] * size[1]];
            for (int by = 0; by < size[1] / 2; by++) {
                for (int bx = 0; bx < size[0] / 3; bx++) {
                    for (int k = 0; k < 6; k++) {
                        int i = Layout.host(size[0], size[1], bx, by, k);
                        assertFalse(used[i], "pixel hosts two shares");
                        used[i] = true;
                    }
                }
            }
        }
    }

    @Test
    void signingChangesNoPixelAndIsAuthentic() {
        Bits page = TestImages.page(60, 40, 1);
        Signed signed = ImageSignature.sign(page);
        assertEquals(page, signed.bits());
        assertTrue(ImageSignature.verify(signed).authentic());
    }

    @Test
    void anUnsignedImageIsNotAuthentic() {
        Bits page = TestImages.page(60, 40, 2);
        int[] alpha = new int[60 * 40];
        java.util.Arrays.fill(alpha, 255);
        assertFalse(ImageSignature.verify(new Signed(page, alpha)).authentic());
    }

    /** The signature is byte for byte what the 2014 program wrote (vector made by running the 2014 code). */
    @Test
    void matchesWhatThe2014ProgramWrote() throws IOException {
        List<String> lines = Files.readAllLines(Path.of("src/test/resources/legacy-vector.txt"));
        String[] size = lines.get(0).split(" ");
        int w = Integer.parseInt(size[0]);
        int h = Integer.parseInt(size[1]);
        Bits bits = Bits.blank(w, h);
        int[] expected = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                bits.set(x, y, lines.get(1 + y).charAt(x) - '0');
            }
            String[] row = lines.get(1 + h + y).split(" ");
            for (int x = 0; x < w; x++) {
                expected[y * w + x] = Integer.parseInt(row[x]);
            }
        }
        Signed signed = ImageSignature.sign(bits);
        assertEquals(bits, signed.bits());
        org.junit.jupiter.api.Assertions.assertArrayEquals(expected, signed.alpha());
    }

    @Test
    void signingPadsToWholeBlocks() {
        Signed signed = ImageSignature.sign(TestImages.page(61, 39, 3));
        assertEquals(63, signed.bits().width());
        assertEquals(40, signed.bits().height());
        assertTrue(ImageSignature.verify(signed).authentic());
    }

    @Test
    void tooShortAnImageIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> ImageSignature.sign(Bits.blank(30, 2)));
    }

    /**
     * The bug from 2014. Two pixels flipped in the same group of three pixels leave that group's parity bit unchanged,
     * and the old check looked at the parity bits only, so the damage was never seen and never repaired. This is the
     * exact case that left 14 pixels wrong: a one-pixel-wide stroke down a block's third column.
     */
    @Test
    void theOneColumnScribbleThat2014MissedIsNowFoundAndRepaired() {
        Signed signed = ImageSignature.sign(TestImages.page(300, 200, 7));
        // make sure the column is white, so blackening it flips both p5 and p6 of the blocks it crosses
        Signed clean = whiteColumnImage(signed);
        Signed damaged = clean.copy();
        for (int y = 30; y < 44; y++) {
            damaged.bits().set(20, y, 0);
            damaged.alpha()[y * 300 + 20] = 255;
        }
        assertTrue(oldParityOnlyCheckMisses(damaged, clean), "this test case must be one the 2014 check could not see");
        assertFalse(ImageSignature.verify(damaged).authentic());
        ImageSignature.Repair repair = ImageSignature.repair(damaged);
        assertTrue(repair.complete());
        assertEquals(clean, repair.image());
    }

    private static Signed whiteColumnImage(Signed s) {
        Bits bits = s.bits().copy();
        for (int y = 30; y < 44; y++) {
            bits.set(20, y, 1);
        }
        return ImageSignature.sign(bits);
    }

    /** The 2014 test, kept only to show the bug: a block counts as changed only if a parity bit changed. */
    private static boolean oldParityOnlyCheckMisses(Signed damaged, Signed original) {
        int w = original.bits().width();
        int h = original.bits().height();
        boolean changed = false;
        for (int by = 0; by < h / 2; by++) {
            for (int bx = 0; bx < w / 3; bx++) {
                int[] before = ImageSignature.secretOf(original.bits(), bx, by);
                int[] after = ImageSignature.secretOf(damaged.bits(), bx, by);
                if (!java.util.Arrays.equals(before, after)) {
                    changed = true;
                    boolean parityChanged = (before[0] >> 2) != (after[0] >> 2);
                    if (parityChanged) {
                        return false;
                    }
                }
            }
        }
        return changed;
    }

    @Test
    void anyTwoFlipsInOneBlockAreFound() {
        Signed base = ImageSignature.sign(TestImages.page(30, 20, 11));
        for (int a = 0; a < 6; a++) {
            for (int b = a + 1; b < 6; b++) {
                Signed damaged = base.copy();
                flip(damaged, 3, 2, a);
                flip(damaged, 3, 2, b);
                assertFalse(ImageSignature.verify(damaged).authentic(), "flips " + a + "," + b);
                assertEquals(base, ImageSignature.repair(damaged).image(), "flips " + a + "," + b);
            }
        }
    }

    private static void flip(Signed s, int bx, int by, int k) {
        int i = Layout.pixel(s.bits().width(), bx, by, k);
        s.bits().px()[i] ^= 1;
    }

    /** Repair is exact for any scribble shorter than half the page, wherever it is and whatever it does to alpha. */
    @Test
    void repairIsExactForRandomScribbles() {
        Random r = new Random(2026);
        for (int round = 0; round < 300; round++) {
            int w = 30 + r.nextInt(120);
            int h = 20 + r.nextInt(100);
            Signed signed = ImageSignature.sign(TestImages.page(w, h, round));
            int sw = signed.bits().width();
            int sh = signed.bits().height();
            int maxH = Math.max(1, sh / 2 - 2);
            int rw = 1 + r.nextInt(sw);
            int rh = 1 + r.nextInt(maxH);
            int x0 = r.nextInt(sw);
            int y0 = r.nextInt(sh);
            int mode = r.nextInt(3);
            Signed damaged = signed.copy();
            for (int dy = 0; dy < rh; dy++) {
                for (int dx = 0; dx < rw; dx++) {
                    int x = x0 + dx;
                    int y = (y0 + dy) % sh; // wraps, since the backups wrap too
                    if (x >= sw) {
                        continue;
                    }
                    int i = y * sw + x;
                    if (mode == 0) {            // black pen, alpha lost
                        damaged.bits().px()[i] = 0;
                        damaged.alpha()[i] = 255;
                    } else if (mode == 1) {     // eraser: white, alpha lost
                        damaged.bits().px()[i] = 1;
                        damaged.alpha()[i] = 255;
                    } else {                    // a tool that keeps alpha but flips the colour
                        damaged.bits().px()[i] ^= 1;
                    }
                }
            }
            ImageSignature.Repair repair = ImageSignature.repair(damaged);
            assertTrue(repair.complete(), "round " + round + " lost blocks");
            assertEquals(signed, repair.image(), "round " + round);
            assertTrue(ImageSignature.verify(repair.image()).authentic());
        }
    }

    @Test
    void scatteredFlipsAreFoundAndRepaired() {
        Random r = new Random(5);
        for (int round = 0; round < 100; round++) {
            Signed signed = ImageSignature.sign(TestImages.page(90, 60, 100 + round));
            Signed damaged = signed.copy();
            for (int k = 0; k < 25; k++) {
                damaged.bits().px()[r.nextInt(damaged.bits().px().length)] ^= 1;
            }
            ImageSignature.Repair repair = ImageSignature.repair(damaged);
            assertTrue(repair.complete(), "round " + round);
            assertEquals(signed, repair.image(), "round " + round);
        }
    }

    @Test
    void damagedHiddenSharesAreFoundAndHealed() {
        Signed signed = ImageSignature.sign(TestImages.page(60, 40, 9));
        Signed damaged = signed.copy();
        damaged.alpha()[5 * 60 + 7] = 255; // one share wiped, pixels untouched
        assertFalse(ImageSignature.verify(damaged).authentic());
        ImageSignature.Repair repair = ImageSignature.repair(damaged);
        assertEquals(0, repair.repaired().size());
        assertEquals(1, repair.healed().size());
        assertEquals(signed, repair.image());
    }

    @Test
    void aWipedPageIsReportedLostNotGuessed() {
        Signed signed = ImageSignature.sign(TestImages.page(60, 40, 4));
        int[] alpha = new int[60 * 40];
        java.util.Arrays.fill(alpha, 255);
        ImageSignature.Repair repair = ImageSignature.repair(new Signed(signed.bits(), alpha));
        assertFalse(repair.complete());
        assertEquals(20 * 20, repair.lost().size()); // 20 x 20 blocks, none guessed
    }
}
