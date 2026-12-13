package io.github.agentic47.imagesignature;

import java.io.IOException;
import java.nio.file.Path;

/** Command line: sign, check, repair, scribble. */
public final class Main {

    private static final String USAGE = """
            imagesignature: an invisible signature that notices edits to a document image and repairs them

              sign     <in-image> <out.png>              turn the page black and white and hide the signature in it
              check    <signed.png>                      say whether it is authentic (exit 0) or tampered (exit 1)
              repair   <signed.png> <out.png>            rebuild damaged blocks (exit 0 all fixed, 1 some lost)
              scribble <signed.png> <out.png> x y w h    black out a rectangle, to try it (keeps the alpha channel)

            The signed file must stay a lossless PNG with its transparency: a JPEG or a flattened copy loses the signature.
            """;

    private Main() {
    }

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("error: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run(String[] a) throws IOException {
        if (a.length == 3 && a[0].equals("sign")) {
            Signed s = ImageSignature.sign(Imaging.readBits(Path.of(a[1])));
            Imaging.writeSigned(s, Path.of(a[2]));
            System.out.printf("signed %dx%d image, %d blocks%n", s.bits().width(), s.bits().height(),
                    Layout.blocksAcross(s.bits().width()) * Layout.blocksDown(s.bits().height()));
            return 0;
        }
        if (a.length == 2 && a[0].equals("check")) {
            ImageSignature.Report r = ImageSignature.verify(Imaging.readSigned(Path.of(a[1])));
            if (r.authentic()) {
                System.out.println("authentic: all " + r.blocks() + " blocks match");
                return 0;
            }
            System.out.println("tampered: " + r.damaged().size() + " of " + r.blocks() + " blocks do not match");
            return 1;
        }
        if (a.length == 3 && a[0].equals("repair")) {
            ImageSignature.Repair r = ImageSignature.repair(Imaging.readSigned(Path.of(a[1])));
            Imaging.writeSigned(r.image(), Path.of(a[2]));
            System.out.printf("repaired %d blocks, re-wrote the hidden shares of %d more, %d could not be recovered%n",
                    r.repaired().size(), r.healed().size(), r.lost().size());
            return r.complete() ? 0 : 1;
        }
        if (a.length == 7 && a[0].equals("scribble")) {
            Signed s = Imaging.readSigned(Path.of(a[1]));
            int x0 = Integer.parseInt(a[3]);
            int y0 = Integer.parseInt(a[4]);
            int w = Integer.parseInt(a[5]);
            int h = Integer.parseInt(a[6]);
            for (int y = Math.max(0, y0); y < Math.min(s.bits().height(), y0 + h); y++) {
                for (int x = Math.max(0, x0); x < Math.min(s.bits().width(), x0 + w); x++) {
                    s.bits().set(x, y, 0);
                    s.alpha()[y * s.bits().width() + x] = 255;
                }
            }
            Imaging.writeSigned(s, Path.of(a[2]));
            return 0;
        }
        System.err.print(USAGE);
        return 2;
    }
}
