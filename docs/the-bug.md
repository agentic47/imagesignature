# The bug I could not find in 2014

In 2014 I wrote an image tool for a course. It hid a signature in a scanned page, noticed when the page was edited, and repaired the damage. It had one flaw: the repaired page was never quite the original. I tried to debug it then, failed, and moved on, because it was good enough to pass the evaluation. Twelve years later I gave it a second attempt. This is the hunt.

## The symptom

Test page, 300 by 200 pixels. Sign it, draw a black bar over some text, check (tampered), repair. Compare the repaired page with the signed one: **14 pixels out of 60,000 are wrong.** Not random noise: when I listed them they were a perfectly straight line, x = 20, y = 30 to 43. The bar's left edge was at x = 20. The edge of the damage had not been repaired.

## What I suspected, and ruled out

1. **The border.** The scheme works on blocks of 3 by 2 pixels, and the old code ignored the leftover columns and rows when the page size is not a multiple of 3 and 2. Plausible, and indeed a real gap (now fixed by padding the page). But 300 is a multiple of 3 and 200 of 2, and x = 20 is nowhere near the border. Not this.
2. **Two shares landing on the same pixel.** The backups of a block live half a page away, so a collision between a block's backup and another block's own share would corrupt both. I checked the mapping: it is a one-to-one map of rows, every pixel hosts exactly one share (the new tests assert it for several sizes). Not this.
3. **The bar destroying the backups.** The bar is 15 rows tall on a 200-row page; backups are 100 rows away. Untouched. Not this.
4. **The repair maths.** Reconstructing a line from two shares mod 17 is easy to get wrong; the 2014 code does it with integer division. I recomputed all pairs by hand and in a test: correct. Not this.

## What it was

The bar started at x = 20. Blocks are 3 pixels wide, so the block at x = 18..20 was cut by the bar: only its **third column** (pixels p5 and p6, one above the other) was inside. Those two white pixels turned black.

The 2014 authentication did this per block: recover the stored secret, then compare only its two **parity bits** with the parity of the actual pixels (a1 = p1 xor p2 xor p3, a2 = p4 xor p5 xor p6). Parity detects one flipped pixel. It does **not** detect two flipped pixels in the same group, because the two flips cancel. p5 and p6 both flipped, so a2 did not change, the block looked fine, and it was never repaired. Along the whole column, seven blocks, 14 pixels.

The proof is one line: also compare the pixel bits themselves with the recovered secret (`s1 == a1a2p1p2` and `s2 == p3p4p5p6`). With that line added to the 2014 code, the same test gives **0 wrong pixels**. I kept the one-column case as a test, and it first checks that the old parity-only check really cannot see it.

## What I changed beyond the fix

- The check now recomputes all six shares of every block from its pixels and compares them with the stored ones, so any change to the pixels is caught, and so is damage to the hidden backups themselves.
- Repair no longer trusts the backups blindly. It keeps only values that can be shares, tries every pair, and takes the secret most shares agree on. It reports blocks it cannot recover instead of guessing.
- The page is padded to whole blocks, so there is no unprotected border.
- No global state, a command line, and tests: 300 random scribbles (pen, eraser, and edits that keep the transparency) repair back to the exact original.
- A browser version, so you can see it.

## Why it took twelve years

The program printed "Image Repaired", and that message was true: it repaired every block it knew about. The bug was in what it did not know about. A check that can only say "yes" to something wrong looks exactly like a check that works; the damage was a handful of pixels at the edge of a scribble, easy to put down to the scribble. What found it was comparing the whole result against the original pixel by pixel instead of looking at the picture, and then asking why the wrong pixels formed a line.
