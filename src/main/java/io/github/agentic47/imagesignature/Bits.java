package io.github.agentic47.imagesignature;

import java.util.Arrays;

/** A black-and-white image: one byte per pixel, 0 = black, 1 = white, row by row. */
public record Bits(int width, int height, byte[] px) {

    public Bits {
        if (width < 1 || height < 1 || px.length != width * height) {
            throw new IllegalArgumentException("bad bit image size");
        }
    }

    public static Bits blank(int width, int height) {
        byte[] px = new byte[width * height];
        Arrays.fill(px, (byte) 1);
        return new Bits(width, height, px);
    }

    public int get(int x, int y) {
        return px[y * width + x];
    }

    public void set(int x, int y, int bit) {
        px[y * width + x] = (byte) bit;
    }

    public Bits copy() {
        return new Bits(width, height, px.clone());
    }

    /** The same image padded with white on the right and bottom to whole 3x2 blocks. */
    public Bits padded() {
        int w = (width + Layout.BLOCK_W - 1) / Layout.BLOCK_W * Layout.BLOCK_W;
        int h = (height + Layout.BLOCK_H - 1) / Layout.BLOCK_H * Layout.BLOCK_H;
        if (w == width && h == height) {
            return this;
        }
        Bits out = blank(w, h);
        for (int y = 0; y < height; y++) {
            System.arraycopy(px, y * width, out.px, y * w, width);
        }
        return out;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Bits b && width == b.width && height == b.height && Arrays.equals(px, b.px);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * width + height) + Arrays.hashCode(px);
    }

    @Override
    public String toString() {
        return "Bits[" + width + "x" + height + "]";
    }
}
