// Run with: node test-js/engine.test.mjs   (checks the browser engine against the Java library's test vector)
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { sign, verify, repair, secretOf } from '../docs/engine.js';

// 1. byte for byte what the 2014 program wrote
const lines = readFileSync(new URL('../src/test/resources/legacy-vector.txt', import.meta.url), 'utf8').split('\n');
const [w, h] = lines[0].split(' ').map(Number);
const bits = new Uint8Array(w * h);
const expected = [];
for (let y = 0; y < h; y++) {
  for (let x = 0; x < w; x++) bits[y * w + x] = Number(lines[1 + y][x]);
  expected.push(...lines[1 + h + y].split(' ').map(Number));
}
const signed = sign({ width: w, height: h, bits });
assert.deepEqual(Array.from(signed.alpha), expected);
assert.ok(verify(signed).authentic);

// 2. the 2014 bug: a one-pixel column, two flips per block
function page(width, height, seed) {
  let s = seed;
  const rnd = (n) => { s = (s * 1103515245 + 12345) & 0x7fffffff; return s % n; };
  const b = new Uint8Array(width * height).fill(1);
  for (let k = 0; k < width * height / 40; k++) {
    const x0 = rnd(width), y0 = rnd(height), ww = 1 + rnd(10), hh = 1 + rnd(3);
    for (let y = y0; y < Math.min(height, y0 + hh); y++) for (let x = x0; x < Math.min(width, x0 + ww); x++) b[y * width + x] = 0;
  }
  return { width, height, bits: b };
}
const base = page(300, 200, 7);
for (let y = 30; y < 44; y++) base.bits[y * 300 + 20] = 1;
const clean = sign(base);
const bad = { ...clean, bits: clean.bits.slice(), alpha: clean.alpha.slice() };
for (let y = 30; y < 44; y++) { bad.bits[y * 300 + 20] = 0; bad.alpha[y * 300 + 20] = 255; }
assert.ok(!verify(bad).authentic);
const fixed = repair(bad);
assert.ok(fixed.complete);
assert.deepEqual(fixed.image.bits, clean.bits);
assert.deepEqual(fixed.image.alpha, clean.alpha);

// 3. random scribbles shorter than half the page are repaired exactly
let seed = 99;
const rnd = (n) => { seed = (seed * 1103515245 + 12345) & 0x7fffffff; return seed % n; };
for (let round = 0; round < 200; round++) {
  const s = sign(page(30 + rnd(120), 20 + rnd(100), round));
  const d = { ...s, bits: s.bits.slice(), alpha: s.alpha.slice() };
  const rw = 1 + rnd(s.width), rh = 1 + rnd(Math.max(1, Math.floor(s.height / 2) - 2));
  const x0 = rnd(s.width), y0 = rnd(s.height), mode = rnd(3);
  for (let dy = 0; dy < rh; dy++) for (let dx = 0; dx < rw; dx++) {
    const x = x0 + dx, y = (y0 + dy) % s.height;
    if (x >= s.width) continue;
    const i = y * s.width + x;
    if (mode === 0) { d.bits[i] = 0; d.alpha[i] = 255; }
    else if (mode === 1) { d.bits[i] = 1; d.alpha[i] = 255; }
    else d.bits[i] ^= 1;
  }
  const r = repair(d);
  assert.ok(r.complete, `round ${round} lost blocks`);
  assert.deepEqual(r.image.bits, s.bits, `round ${round}`);
  assert.deepEqual(r.image.alpha, s.alpha, `round ${round}`);
}
assert.deepEqual(secretOf(signed, 0, 0).length, 2);
console.log('engine.js: all checks pass');
