package io.github.agentic47.imagesignature;

import java.util.Random;

/** Page-like test images: white paper with random dark strokes. */
final class TestImages {

    private TestImages() {
    }

    static Bits page(int width, int height, long seed) {
        Random r = new Random(seed);
        Bits bits = Bits.blank(width, height);
        for (int k = 0; k < width * height / 40; k++) {
            int x0 = r.nextInt(width);
            int y0 = r.nextInt(height);
            int w = 1 + r.nextInt(10);
            int h = 1 + r.nextInt(3);
            for (int y = y0; y < Math.min(height, y0 + h); y++) {
                for (int x = x0; x < Math.min(width, x0 + w); x++) {
                    bits.set(x, y, 0);
                }
            }
        }
        return bits;
    }
}
