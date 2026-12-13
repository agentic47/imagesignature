# imagesignature

Hide an invisible signature in a black-and-white document image. If anyone edits the page, it notices; and it can rebuild the original from backups hidden elsewhere in the same image.

![Sign a page, scribble on it, check, repair](docs/demo.gif)

**Try it in your browser:** <https://agentic47.github.io/imagesignature/> (or `docs/index.html`, see below). Sign a sample receipt, scribble over the amount, press Check, press Repair. Nothing is uploaded; it all runs on the page.

## Why it exists

A scan of a document is easy to alter without a trace. This is a *fragile watermark*: the signature is built so that any change to the pixels breaks it, and it carries enough redundancy to put the page back. It was my first Java project in 2014, a reimplementation of an IEEE paper on secret-sharing watermarks ([Secret sharing based watermarking for authentication and self-recovery of document images](https://ieeexplore.ieee.org/document/5893939)). It worked well enough to pass the course, but with a bug I could never find. I rebuilt it in 2026 and found it (see below).

## How it works

1. The page is turned black and white and cut into blocks of 3 by 2 pixels: six bits, plus two parity bits, make two 4-bit secrets.
2. Each block's secret is split with **Shamir's secret sharing** over the field of 17 elements (a straight line `y = s1·x + s2`; the shares are its values at x = 1..6; any two shares give the line back).
3. The six shares are hidden in the **alpha channel** of the PNG (alpha 238 to 254, so nothing visible changes). Two sit in the block's own pixels; four sit half a page away (wrapping around), so a scribble over a block does not wipe its backups. Every pixel hosts exactly one share.
4. **Check** recomputes the six shares each block's pixels should have and compares them with the hidden ones. **Repair** collects the shares of a damaged block that still look valid, finds the secret most of them agree on, and rebuilds the pixels. A block is recovered exactly while at least two of its shares survive, so any scribble up to about half the page height can be undone.

Tick "show the hidden signature" in the demo to see the shares; the ghost text is the backups, half a page away from where they belong:

![The hidden signature](docs/xray.png)

## The bug I could not find in 2014

Repair left a few pixels wrong. My 2014 check only compared the two *parity* bits of each block. A parity bit is blind to two flips in the same group of three pixels: they cancel. A one-pixel-wide stroke down a block's third column flips exactly two pixels per block, so those blocks were never flagged and never repaired: 14 of 60,000 pixels in my test. The fix is to compare all six shares, not the parity bits alone (the one-line patch is `s1 == a1a2p1p2 && s2 == p3p4p5p6`; the rebuild goes further and recomputes every share). It is pinned by a test, `theOneColumnScribbleThat2014MissedIsNowFoundAndRepaired`, and by 300 random scribbles that must repair exactly. More in [`docs/the-bug.md`](docs/the-bug.md).

## Run it

Requires JDK 25 and Maven.

```sh
mvn package                                   # builds and runs the tests
java -jar target/imagesignature-1.0.0.jar sign page.jpg signed.png
java -jar target/imagesignature-1.0.0.jar check signed.png              # exit 0 authentic, 1 tampered
java -jar target/imagesignature-1.0.0.jar scribble signed.png bad.png 40 30 90 12   # black out a rectangle, to try it
java -jar target/imagesignature-1.0.0.jar check bad.png
java -jar target/imagesignature-1.0.0.jar repair bad.png fixed.png
```

The browser demo is plain JavaScript modules, so serve the folder: `python3 -m http.server -d docs` and open <http://localhost:8000>. Its engine (`docs/engine.js`) is a port of the Java one; `node test-js/engine.test.mjs` checks it against the same test vector as the Java tests, which was produced by running the original 2014 program.

**Limits, honestly:** the signature lives in the transparency, so the signed file must stay a lossless PNG. A JPEG, or any tool that flattens transparency, erases it (check then says "not authentic" and repair says it cannot recover anything). Colour and grey images are reduced to black and white first, as in the paper. This is for detecting edits to scans, not encryption, and not proof against someone who knows the scheme.

## History

First written in July 2014 as a NetBeans project (Swing window, global state, no tests); that version is tagged `v0-2014` and its commits are the start of this history. Rebuilt in December 2026: a small library with no global state, a command line, tests, the repair bug fixed, the browser demo. The shares written by the new code are byte for byte the ones the 2014 program wrote (a test checks it against a vector produced by the old code), so an image signed in 2014 (whose size is a whole number of 3x2 blocks) still verifies.

## Credits

The 2014 project was a group effort, and the first version of this README named the people who helped:

- Aditya Mohandasan (aditya.mohandasan@gmail.com)
- Dhruv Nambiar (dhruvnam@gmail.com)
- Linta Sheelkumar (lintasheelkumar@gmail.com)

Their commits are not in this history, which only holds the author's own commits.

## Licence

[MIT](LICENSE)
