import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PUBLIC_DIR = path.resolve(__dirname, '../public');

// CRC32 table for valid PNG chunks
const crcTable = new Uint32Array(256);
for (let i = 0; i < 256; i++) {
  let c = i;
  for (let k = 0; k < 8; k++) {
    c = (c & 1) ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
  }
  crcTable[i] = c >>> 0;
}

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    c = crcTable[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

function pngChunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const typeBuf = Buffer.from(type, 'ascii');
  const crcBuf = Buffer.alloc(4);
  crcBuf.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
  return Buffer.concat([len, typeBuf, data, crcBuf]);
}

function encodePng(width, height, rgba) {
  const signature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 6; // RGBA
  ihdr[10] = 0;
  ihdr[11] = 0;
  ihdr[12] = 0;

  const stride = width * 4;
  const raw = Buffer.alloc((stride + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (stride + 1)] = 0;
    rgba.copy(raw, y * (stride + 1) + 1, y * stride, (y + 1) * stride);
  }
  const compressed = zlib.deflateSync(raw, { level: 9 });

  return Buffer.concat([
    signature,
    pngChunk('IHDR', ihdr),
    pngChunk('IDAT', compressed),
    pngChunk('IEND', Buffer.alloc(0)),
  ]);
}

function sdRoundedBox(px, py, cx, cy, hw, hh, r) {
  const qx = Math.abs(px - cx) - hw + r;
  const qy = Math.abs(py - cy) - hh + r;
  const outside = Math.hypot(Math.max(qx, 0), Math.max(qy, 0));
  const inside = Math.min(Math.max(qx, qy), 0);
  return outside + inside - r;
}

function blend(dst, idx, r, g, b, a) {
  if (a <= 0) return;
  const srcA = Math.min(1, Math.max(0, a));
  const dstA = dst[idx + 3] / 255;
  const outA = srcA + dstA * (1 - srcA);
  if (outA <= 0) return;
  dst[idx] = Math.round((r * srcA + dst[idx] * dstA * (1 - srcA)) / outA);
  dst[idx + 1] = Math.round((g * srcA + dst[idx + 1] * dstA * (1 - srcA)) / outA);
  dst[idx + 2] = Math.round((b * srcA + dst[idx + 2] * dstA * (1 - srcA)) / outA);
  dst[idx + 3] = Math.round(outA * 255);
}

function renderIcon(size) {
  const rgba = Buffer.alloc(size * size * 4);
  const s = size / 512;

  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const px = (x + 0.5) / s;
      const py = (y + 0.5) / s;
      const idx = (y * size + x) * 4;

      // Outer rounded background
      const dBg = sdRoundedBox(px, py, 256, 256, 256, 256, 112);
      const bgAlpha = Math.min(1, Math.max(0, 0.5 - dBg * s));
      if (bgAlpha <= 0) continue;
      blend(rgba, idx, 11, 15, 23, bgAlpha);

      // Subtle inner border ring
      const dRing = Math.abs(sdRoundedBox(px, py, 256, 256, 232, 232, 92)) - 5;
      const ringAlpha = Math.min(1, Math.max(0, 0.5 - dRing * s));
      blend(rgba, idx, 30, 41, 59, ringAlpha * bgAlpha);

      // Four 2x2 portal tiles
      const tiles = [
        { cx: 174, cy: 174, fill: [59, 130, 246], stroke: null },
        { cx: 338, cy: 174, fill: [30, 41, 59], stroke: [51, 65, 85] },
        { cx: 174, cy: 338, fill: [30, 41, 59], stroke: [51, 65, 85] },
        { cx: 338, cy: 338, fill: [30, 41, 59], stroke: [51, 65, 85] },
      ];

      for (const t of tiles) {
        const dTile = sdRoundedBox(px, py, t.cx, t.cy, 62, 62, 28);
        const aFill = Math.min(1, Math.max(0, 0.5 - dTile * s));
        if (aFill > 0) {
          blend(rgba, idx, t.fill[0], t.fill[1], t.fill[2], aFill);
        }
        if (t.stroke) {
          const dStroke = Math.abs(dTile) - 4;
          const aStroke = Math.min(1, Math.max(0, 0.5 - dStroke * s));
          if (aStroke > 0) {
            blend(rgba, idx, t.stroke[0], t.stroke[1], t.stroke[2], aStroke);
          }
        }
      }

      // Online status dot in top-right tile
      const dDot = Math.hypot(px - 338, py - 174) - 20;
      const aDot = Math.min(1, Math.max(0, 0.5 - dDot * s));
      if (aDot > 0) {
        blend(rgba, idx, 34, 197, 94, aDot);
      }
    }
  }

  return encodePng(size, size, rgba);
}

for (const size of [192, 512]) {
  const outPath = path.join(PUBLIC_DIR, `icon-${size}.png`);
  fs.writeFileSync(outPath, renderIcon(size));
  console.log(`Generated ${outPath}`);
}
