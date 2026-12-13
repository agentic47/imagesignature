package io.github.agentic47.imagesignature;

import java.util.Arrays;

/**
 * A signed image: the black-and-white pixels plus the alpha channel that carries the shares.
 *
 * @param alpha one value per pixel, row by row; 255 means "no share here" and an unsigned image is all 255
 */
public record Signed(Bits bits, int[] alpha) {

    public Signed {
        if (alpha.length != bits.px().length) {
            throw new IllegalArgumentException("alpha does not match the image");
        }
    }

    public Signed copy() {
        return new Signed(bits.copy(), alpha.clone());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Signed s && bits.equals(s.bits) && Arrays.equals(alpha, s.alpha);
    }

    @Override
    public int hashCode() {
        return 31 * bits.hashCode() + Arrays.hashCode(alpha);
    }
}
