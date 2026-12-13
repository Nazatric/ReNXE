#!/usr/bin/env node
/**
 * Real console logo rasterization: anthonycaccese/art-book-next-es-de SVGs (fallback
 * fabricecaruso/es-theme-carbon) -> pure-white 512x256 WebP drawables with a soft shadow.
 *
 * NO XML/VectorDrawable guessing — every pixel comes from the real SVG through
 * librsvg (sharp). Each logo is auto-trimmed to its ink, proportionally fitted into
 * 440x190, centred on 512x256, forced white, and HARD-FAILED when the final ink
 * bounding box is under 120x45 or empty.
 *
 * Usage: node tools/rasterize_logos.mjs <artbook_logos_dir> <carbon_logos_dir> <out_dir>
 */
import fs from 'node:fs';
import path from 'node:path';
import sharp from 'sharp';

const [artDir, carbonDir, outDir] = process.argv.slice(2);
if (!artDir || !carbonDir || !outDir) {
  console.error('usage: rasterize_logos.mjs <artbook_logos_dir> <carbon_logos_dir> <out_dir>');
  process.exit(2);
}

// Every exact platform id the Game Store resolves (platformIconFor / EXACT_LOGOS).
const IDS = [
  '3do', 'amiga', 'apple2', 'arcade', 'atari2600', 'atarijaguar', 'c64', 'cdimono1',
  'channelf', 'cps1', 'desktop', 'dos', 'dreamcast', 'epic', 'famicom', 'fba', 'fbneo',
  'gamegear', 'gb', 'gba', 'gbc', 'gc', 'macintosh', 'mame', 'mastersystem', 'megadrive',
  'msx', 'n3ds', 'n64', 'nds', 'neogeo', 'nes', 'ngpc', 'odyssey2', 'pc', 'pcengine',
  'pico8', 'ports', 'ps2', 'ps3', 'ps4', 'psp', 'psvita', 'psx', 'saturn', 'scummvm',
  'sega32x', 'segacd', 'sfc', 'snes', 'steam', 'switch', 'tg16', 'virtualboy', 'wii',
  'wiiu', 'windows', 'wonderswan', 'xbox', 'xbox360', 'zxspectrum',
];

const CANVAS_W = 512;
const CANVAS_H = 256;
const FIT_W = 440;
const FIT_H = 190;
const MIN_INK_W = 120;
const MIN_INK_H = 45;
const INK_ALPHA = 16;

/** Ink bounding box (alpha > INK_ALPHA) of an RGBA raw buffer, or null when empty. */
function inkBox(rgba, width, height) {
  let minX = width, minY = height, maxX = -1, maxY = -1, count = 0;
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      if (rgba[(y * width + x) * 4 + 3] > INK_ALPHA) {
        if (x < minX) minX = x;
        if (x > maxX) maxX = x;
        if (y < minY) minY = y;
        if (y > maxY) maxY = y;
        count++;
      }
    }
  }
  return maxX < 0 ? null : { left: minX, top: minY, w: maxX - minX + 1, h: maxY - minY + 1, count };
}

/** RGB forced to white wherever the pixel is visible (alpha kept). */
function whiten(rgba) {
  const out = Buffer.allocUnsafe(rgba.length);
  for (let i = 0; i < rgba.length; i += 4) {
    const a = rgba[i + 3];
    out[i] = 255; out[i + 1] = 255; out[i + 2] = 255; out[i + 3] = a;
  }
  return out;
}

/** Black, alpha-driven copy of the buffer (the shadow source). */
function toShadow(rgba, strength) {
  const out = Buffer.allocUnsafe(rgba.length);
  for (let i = 0; i < rgba.length; i += 4) {
    out[i] = 0; out[i + 1] = 0; out[i + 2] = 0;
    out[i + 3] = Math.round(rgba[i + 3] * strength);
  }
  return out;
}

function findSvg(id) {
  for (const dir of [artDir, carbonDir]) {
    const p = path.join(dir, `${id}.svg`);
    if (fs.existsSync(p)) return p;
  }
  return null;
}

async function rasterize(id) {
  const svg = findSvg(id);
  if (!svg) throw new Error(`no SVG for ${id} in art-book or es-carbon`);

  // Render the real SVG large, transparent background, straight alpha.
  const { data, info } = await sharp(svg, { density: 300, limitInputPixels: false })
    .resize(1600, 1600, { fit: 'inside', background: { r: 0, g: 0, b: 0, alpha: 0 } })
    .ensureAlpha()
    .raw()
    .toBuffer({ resolveWithObject: true });
  if (info.channels !== 4) throw new Error(`${id}: expected RGBA, got ${info.channels}`);

  const box = inkBox(data, info.width, info.height);
  if (!box) throw new Error(`${id}: SVG rendered with zero ink`);

  // Trim to ink, force white, fit proportionally into the 440x190 slot.
  const white = whiten(data);
  const fitted = await sharp(white, { raw: { width: info.width, height: info.height, channels: 4 } })
    .extract({ left: box.left, top: box.top, width: box.w, height: box.h })
    .resize(FIT_W, FIT_H, { fit: 'inside', background: { r: 0, g: 0, b: 0, alpha: 0 } })
    .raw()
    .toBuffer({ resolveWithObject: true });
  const fw = fitted.info.width;
  const fh = fitted.info.height;

  // Soft shadow: black from the shape's alpha, blurred, nudged down.
  const shadowRaw = await sharp(toShadow(fitted.data, 0.55), {
    raw: { width: fw, height: fh, channels: 4 },
  })
    .blur(5)
    .raw()
    .toBuffer();

  const shape = { input: fitted.data, raw: { width: fw, height: fh, channels: 4 } };
  const shadow = { input: shadowRaw, raw: { width: fw, height: fh, channels: 4 } };
  const x = Math.round((CANVAS_W - fw) / 2);
  const y = Math.round((CANVAS_H - fh) / 2);

  const canvas = await sharp({
    create: { width: CANVAS_W, height: CANVAS_H, channels: 4, background: { r: 0, g: 0, b: 0, alpha: 0 } },
  })
    .composite([
      { ...shadow, left: x, top: y + 3 },
      { ...shape, left: x, top: y },
    ])
    .png()
    .toBuffer();

  const final = await sharp(canvas).raw().toBuffer({ resolveWithObject: true });
  const fbox = inkBox(final.data, final.info.width, final.info.height);
  if (!fbox) throw new Error(`${id}: empty canvas after compositing`);
  if (fbox.w < MIN_INK_W || fbox.h < MIN_INK_H) {
    throw new Error(`${id}: ink bbox ${fbox.w}x${fbox.h} below ${MIN_INK_W}x${MIN_INK_H}`);
  }

  fs.mkdirSync(outDir, { recursive: true });
  await sharp(canvas)
    .webp({ quality: 92, alphaQuality: 100, effort: 4 })
    .toFile(path.join(outDir, `logo_${id}.webp`));
  return { id, w: fbox.w, h: fbox.h, ink: fbox.count };
}

const results = [];
const failed = [];
for (const id of IDS) {
  try {
    const r = await rasterize(id);
    results.push(r);
    console.log(`ok ${id} ink=${r.w}x${r.h}`);
  } catch (e) {
    failed.push(id);
    console.error(`FAIL ${id}: ${e.message}`);
  }
}
console.log(`rasterized ${results.length}/${IDS.length} logos -> ${outDir}`);
if (failed.length) {
  console.error(`failed: ${failed.join(', ')}`);
  process.exit(1);
}
