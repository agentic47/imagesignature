package io.github.agentic47.imagesignature;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MainTest {

    @TempDir
    Path dir;

    @Test
    void signScribbleCheckRepairThroughPngFiles() throws IOException {
        Bits page = TestImages.page(200, 120, 21);
        String in = dir.resolve("page.png").toString();
        String signed = dir.resolve("signed.png").toString();
        String bad = dir.resolve("bad.png").toString();
        String fixed = dir.resolve("fixed.png").toString();
        Imaging.writeBits(page, Path.of(in));

        assertEquals(0, Main.run(new String[] {"sign", in, signed}));
        assertEquals(0, Main.run(new String[] {"check", signed}));
        assertEquals(0, Main.run(new String[] {"scribble", signed, bad, "40", "30", "90", "12"}));
        assertEquals(1, Main.run(new String[] {"check", bad}));
        assertEquals(0, Main.run(new String[] {"repair", bad, fixed}));
        assertEquals(0, Main.run(new String[] {"check", fixed}));
        assertEquals(Imaging.readSigned(Path.of(signed)), Imaging.readSigned(Path.of(fixed)));
        assertEquals(page.padded(), Imaging.readSigned(Path.of(fixed)).bits());
    }

    @Test
    void aJpegCopyHasLostItsSignature() throws IOException {
        Bits page = TestImages.page(60, 40, 22);
        Path signed = dir.resolve("s.png");
        Imaging.writeSigned(ImageSignature.sign(page), signed);
        java.awt.image.BufferedImage rgb = new java.awt.image.BufferedImage(60, 40, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(signed.toFile());
        rgb.getGraphics().drawImage(src, 0, 0, java.awt.Color.WHITE, null);
        Path flat = dir.resolve("flat.png");
        javax.imageio.ImageIO.write(rgb, "png", flat.toFile());
        assertEquals(1, Main.run(new String[] {"check", flat.toString()}));
        assertEquals(1, Main.run(new String[] {"repair", flat.toString(), dir.resolve("o.png").toString()}));
    }
}
