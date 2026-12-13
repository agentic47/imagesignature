// imagesignature engine for the browser and Node: the same scheme as the Java library in src/main.
// A black-and-white image is { width, height, bits: Uint8Array (0 black, 1 white) }; a signed image adds
// alpha: Int32Array (255 = no share here). Blocks are 3 pixels across and 2 down.

export const BLOCK_W = 3;
export const BLOCK_H = 2;
const MOD = 17;
const ALPHA_BASE = 238;

const split = (s1, s2) => Array.from({ length: 6 }, (_, i) => (s1 * (i + 1) + s2) % MOD);
const isShareAlpha = (a) => a >= ALPHA_BASE && a < ALPHA_BASE + MOD;
const inverse = (a) => { for (let b = 1; b < MOD; b++) if (a * b % MOD === 1) return b; throw new Error('no inverse'); };
const mod = (a) => ((a % MOD) + MOD) % MOD;

function recover(xa, ya, xb, yb) {
  const slope = mod((yb - ya) * inverse(mod(xb - xa)));
  const intercept = mod(ya - slope * xa);
  return slope > 15 || intercept > 15 ? null : [slope, intercept];
}

const pixelIndex = (w, bx, by, k) => (by * BLOCK_H + (k & 1)) * w + bx * BLOCK_W + (k >> 1);

function hostIndex(w, h, bx, by, k) {
  const x = bx * BLOCK_W + (k < 2 ? 0 : Math.floor((k - 2) / 2) + 1);
  let y = by * BLOCK_H + (k & 1);
  if (k >= 2) y = (y + Math.floor(h / 2)) % h;
  return y * w + x;
}

export function secretOf(img, bx, by) {
  const p = [0, 1, 2, 3, 4, 5].map((k) => img.bits[pixelIndex(img.width, bx, by, k)]);
  const a1 = p[0] ^ p[1] ^ p[2];
  const a2 = p[3] ^ p[4] ^ p[5];
  return [a1 * 8 + a2 * 4 + p[0] * 2 + p[1], p[2] * 8 + p[3] * 4 + p[4] * 2 + p[5]];
}

function consistent([s1, s2]) {
  const a1 = (s1 >> 3) & 1, a2 = (s1 >> 2) & 1, p1 = (s1 >> 1) & 1, p2 = s1 & 1;
  const p3 = (s2 >> 3) & 1, p4 = (s2 >> 2) & 1, p5 = (s2 >> 1) & 1, p6 = s2 & 1;
  return a1 === (p1 ^ p2 ^ p3) && a2 === (p4 ^ p5 ^ p6);
}

function writePixels(img, bx, by, [s1, s2]) {
  const p = [(s1 >> 1) & 1, s1 & 1, (s2 >> 3) & 1, (s2 >> 2) & 1, (s2 >> 1) & 1, s2 & 1];
  for (let k = 0; k < 6; k++) img.bits[pixelIndex(img.width, bx, by, k)] = p[k];
}

function writeShares(img, bx, by, [s1, s2]) {
  const shares = split(s1, s2);
  for (let k = 0; k < 6; k++) img.alpha[hostIndex(img.width, img.height, bx, by, k)] = ALPHA_BASE + shares[k];
}

function sharesMatch(img, bx, by, [s1, s2]) {
  const shares = split(s1, s2);
  for (let k = 0; k < 6; k++) {
    if (img.alpha[hostIndex(img.width, img.height, bx, by, k)] !== ALPHA_BASE + shares[k]) return false;
  }
  return true;
}

const requireBlocks = (img) => {
  if (img.width % BLOCK_W || img.height % BLOCK_H) throw new Error('not a signed image: size is not whole 3x2 blocks');
};

/** Pads with white to whole blocks and hides the signature. */
export function sign({ width, height, bits }) {
  const w = Math.ceil(width / BLOCK_W) * BLOCK_W;
  const h = Math.ceil(height / BLOCK_H) * BLOCK_H;
  if (h < 4) throw new Error('the image needs at least 4 rows to hide the backups');
  const padded = new Uint8Array(w * h).fill(1);
  for (let y = 0; y < height; y++) padded.set(bits.subarray(y * width, y * width + width), y * w);
  const img = { width: w, height: h, bits: padded, alpha: new Int32Array(w * h).fill(255) };
  for (let by = 0; by < h / BLOCK_H; by++) {
    for (let bx = 0; bx < w / BLOCK_W; bx++) writeShares(img, bx, by, secretOf(img, bx, by));
  }
  return img;
}

/** Every block whose pixels or hidden shares do not match the signature. */
export function verify(img) {
  requireBlocks(img);
  const damaged = [];
  const across = img.width / BLOCK_W, down = img.height / BLOCK_H;
  for (let by = 0; by < down; by++) {
    for (let bx = 0; bx < across; bx++) {
      if (!sharesMatch(img, bx, by, secretOf(img, bx, by))) damaged.push({ bx, by });
    }
  }
  return { blocks: across * down, damaged, authentic: damaged.length === 0 };
}

function recoverSecret(img, bx, by, current) {
  const xs = [], ys = [];
  for (let k = 0; k < 6; k++) {
    const a = img.alpha[hostIndex(img.width, img.height, bx, by, k)];
    if (isShareAlpha(a)) { xs.push(k + 1); ys.push(a - ALPHA_BASE); }
  }
  let best = null, bestScore = 0, tie = false;
  for (let i = 0; i < xs.length; i++) {
    for (let j = i + 1; j < xs.length; j++) {
      const c = recover(xs[i], ys[i], xs[j], ys[j]);
      if (!c || !consistent(c)) continue;
      let support = 0;
      for (let m = 0; m < xs.length; m++) if ((c[0] * xs[m] + c[1]) % MOD === ys[m]) support++;
      const score = support + (c[0] === current[0] && c[1] === current[1] ? 0.5 : 0);
      if (best && c[0] === best[0] && c[1] === best[1]) continue;
      if (score > bestScore) { best = c; bestScore = score; tie = false; } else if (score === bestScore) tie = true;
    }
  }
  return best && !tie ? best : null;
}

/** Rebuilds what it can. Returns a new image plus the blocks repaired, healed (only hidden shares were hurt) and lost. */
export function repair(img) {
  requireBlocks(img);
  const out = { width: img.width, height: img.height, bits: img.bits.slice(), alpha: img.alpha.slice() };
  const repaired = [], healed = [], lost = [];
  for (let by = 0; by < img.height / BLOCK_H; by++) {
    for (let bx = 0; bx < img.width / BLOCK_W; bx++) {
      const current = secretOf(out, bx, by);
      if (sharesMatch(img, bx, by, current)) continue;
      const secret = recoverSecret(img, bx, by, current);
      if (!secret) { lost.push({ bx, by }); continue; }
      if (secret[0] === current[0] && secret[1] === current[1]) healed.push({ bx, by });
      else { writePixels(out, bx, by, secret); repaired.push({ bx, by }); }
    }
  }
  for (const b of [...repaired, ...healed]) writeShares(out, b.bx, b.by, secretOf(out, b.bx, b.by));
  return { image: out, repaired, healed, lost, complete: lost.length === 0 };
}

/** Grey picture (RGBA bytes) to black and white, cut halfway between the darkest and the lightest grey. */
export function binarize(rgba, width, height) {
  const grey = new Uint8Array(width * height);
  let min = 255, max = 0;
  for (let i = 0; i < grey.length; i++) {
    const g = Math.floor((rgba[4 * i] + rgba[4 * i + 1] + rgba[4 * i + 2]) / 3);
    grey[i] = g; if (g < min) min = g; if (g > max) max = g;
  }
  const cut = Math.floor((min + max) / 2);
  return { width, height, bits: grey.map((g) => (g < cut ? 0 : 1)) };
}
