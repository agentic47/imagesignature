package io.github.agentic47.imagesignature;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Reading and writing images: the only place that touches AWT. */
public final class Imaging {

    private Imaging() {
    }

    /**
     * Reads any image as black and white. Grey level is the mean of red, green and blue; the cut-off is halfway between
     * the darkest and the lightest grey in the picture, as in the 2014 program, so a scan of a page with grey paper
     * still comes out as dark text on white.
     */
    public static Bits readBits(Path file) throws IOException {
        BufferedImage img = read(file);
        int w = img.getWidth();
        int h = img.getHeight();
        int[] grey = new int[w * h];
        int min = 255;
        int max = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int g = grey(img.getRGB(x, y));
                grey[y * w + x] = g;
                min = Math.min(min, g);
                max = Math.max(max, g);
            }
        }
        int cut = (min + max) / 2;
        byte[] px = new byte[w * h];
        for (int i = 0; i < px.length; i++) {
            px[i] = (byte) (grey[i] < cut ? 0 : 1);
        }
        return new Bits(w, h, px);
    }

    /** Reads a signed PNG: pixels are black or white (a grey of 128 or more counts as white), alpha carries the shares. */
    public static Signed readSigned(Path file) throws IOException {
        BufferedImage img = read(file);
        int w = img.getWidth();
        int h = img.getHeight();
        byte[] px = new byte[w * h];
        int[] alpha = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = img.getRGB(x, y);
                px[y * w + x] = (byte) (grey(argb) >= 128 ? 1 : 0);
                alpha[y * w + x] = argb >>> 24;
            }
        }
        return new Signed(new Bits(w, h, px), alpha);
    }

    public static void writeSigned(Signed signed, Path file) throws IOException {
        Bits bits = signed.bits();
        BufferedImage img = new BufferedImage(bits.width(), bits.height(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < bits.height(); y++) {
            for (int x = 0; x < bits.width(); x++) {
                int rgb = bits.get(x, y) == 1 ? 0xFFFFFF : 0;
                img.setRGB(x, y, signed.alpha()[y * bits.width() + x] << 24 | rgb);
            }
        }
        write(img, file);
    }

    public static void writeBits(Bits bits, Path file) throws IOException {
        BufferedImage img = new BufferedImage(bits.width(), bits.height(), BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < bits.height(); y++) {
            for (int x = 0; x < bits.width(); x++) {
                img.setRGB(x, y, bits.get(x, y) == 1 ? 0xFFFFFF : 0);
            }
        }
        write(img, file);
    }

    private static int grey(int argb) {
        return ((argb >> 16 & 0xFF) + (argb >> 8 & 0xFF) + (argb & 0xFF)) / 3;
    }

    private static BufferedImage read(Path file) throws IOException {
        BufferedImage img = ImageIO.read(file.toFile());
        if (img == null) {
            throw new IOException("not an image I can read: " + file.getFileName());
        }
        return img;
    }

    private static void write(BufferedImage img, Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        if (!ImageIO.write(img, "png", file.toFile())) {
            throw new IOException("no PNG writer available");
        }
    }
}
