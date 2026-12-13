package io.github.agentic47.imagesignature;

/**
 * Where everything sits. The image is cut into blocks of 3 pixels across and 2 down (6 pixels p1..p6, read down each
 * column, left to right). Each block yields six shares:
 * <ul>
 *   <li>shares 1 and 2 live in the alpha of the block's own left column (p1 and p2);</li>
 *   <li>shares 3..6 live in the alpha of the other two columns, but half the image height further down (wrapping
 *       around), so a scribble over a block does not also wipe the block's backup.</li>
 * </ul>
 * Every pixel hosts exactly one share.
 */
final class Layout {

    static final int BLOCK_W = 3;
    static final int BLOCK_H = 2;

    private Layout() {
    }

    static int blocksAcross(int width) {
        return width / BLOCK_W;
    }

    static int blocksDown(int height) {
        return height / BLOCK_H;
    }

    /** Index into the pixel array of pixel k (0..5, meaning p1..p6) of the block at (bx, by). */
    static int pixel(int width, int bx, int by, int k) {
        return (by * BLOCK_H + (k & 1)) * width + bx * BLOCK_W + (k >> 1);
    }

    /** Index into the pixel array of the pixel that hosts share k (0..5, meaning share 1..6) of the block at (bx, by). */
    static int host(int width, int height, int bx, int by, int k) {
        int x = bx * BLOCK_W + (k < 2 ? 0 : (k - 2) / 2 + 1);
        int y = by * BLOCK_H + (k & 1);
        if (k >= 2) {
            y = (y + height / 2) % height;
        }
        return y * width + x;
    }
}
