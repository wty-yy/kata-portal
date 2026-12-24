// Pure-JS ISO/IEC 18004 QR Code encoder (Byte mode, Versions 1..10, ECC L & M)
// Zero external dependencies; works identically in browsers and Node.js.

export const MIN_VERSION = 1;
export const MAX_VERSION = 10;

// Total data + EC codewords for Versions 1..10 (1-indexed)
const TOTAL_CODEWORDS = [0, 26, 44, 70, 100, 134, 172, 196, 242, 292, 346];

// ISO/IEC 18004 Table 9: [ecCodewordsPerBlock, numBlocks] for Versions 1..10
const ECC_TABLE = {
  L: [
    null,
    [7, 1],
    [10, 1],
    [15, 1],
    [20, 1],
    [26, 1],
    [18, 2],
    [20, 2],
    [24, 2],
    [30, 2],
    [18, 4],
  ],
  M: [
    null,
    [10, 1],
    [16, 1],
    [26, 1],
    [18, 2],
    [24, 2],
    [16, 4],
    [18, 4],
    [22, 4],
    [22, 5],
    [26, 5],
  ],
};

// Format indicator bits (ISO/IEC 18004 Table 25)
const ECC_FORMAT_BITS = {
  L: 0b01,
  M: 0b00,
};

// Alignment pattern center coordinates for Versions 1..10 (ISO/IEC 18004 Annex E)
const ALIGNMENT_POSITIONS = [
  null,
  [],
  [6, 18],
  [6, 22],
  [6, 26],
  [6, 30],
  [6, 34],
  [6, 22, 38],
  [6, 24, 42],
  [6, 26, 46],
  [6, 28, 50],
];

const UTF8_ENCODER = new TextEncoder();

function normalizeEcc(ecc) {
  const upper = String(ecc || 'M').toUpperCase();
  if (upper !== 'L' && upper !== 'M') {
    throw new RangeError(`Unsupported ECC level "${ecc}"; expected "L" or "M"`);
  }
  return upper;
}

/**
 * Return maximum UTF-8 byte capacity for a given QR version (1..10) and ECC ('L' | 'M').
 */
export function getQrCapacity(version, ecc = 'M') {
  if (!Number.isInteger(version) || version < MIN_VERSION || version > MAX_VERSION) {
    throw new RangeError(`QR version must be an integer between ${MIN_VERSION} and ${MAX_VERSION}`);
  }
  const level = normalizeEcc(ecc);
  const [ecPerBlock, numBlocks] = ECC_TABLE[level][version];
  const dataCodewords = TOTAL_CODEWORDS[version] - ecPerBlock * numBlocks;
  const countBits = version <= 9 ? 8 : 16;
  const headerBits = 4 + countBits; // 4-bit Byte mode indicator + char count indicator
  return Math.floor((dataCodewords * 8 - headerBits) / 8);
}

// Multiply two elements in GF(256) modulo primitive polynomial 0x11d (x^8 + x^4 + x^3 + x^2 + 1)
function gfMul(a, b) {
  let x = a;
  let y = b;
  let out = 0;
  for (let i = 0; i < 8; i += 1) {
    if (y & 1) out ^= x;
    const hi = x & 0x80;
    x = (x << 1) & 0xff;
    if (hi) x ^= 0x1d;
    y >>>= 1;
  }
  return out;
}

function rsGeneratorPoly(degree) {
  const poly = new Uint8Array(degree);
  poly[degree - 1] = 1;
  let root = 1;
  for (let i = 0; i < degree; i += 1) {
    for (let j = 0; j < degree; j += 1) {
      poly[j] = gfMul(poly[j], root);
      if (j + 1 < degree) {
        poly[j] ^= poly[j + 1];
      }
    }
    root = gfMul(root, 2);
  }
  return poly;
}

function rsComputeRemainder(data, ecCount) {
  const gen = rsGeneratorPoly(ecCount);
  const rem = new Uint8Array(ecCount);
  for (let i = 0; i < data.length; i += 1) {
    const factor = data[i] ^ rem[0];
    for (let j = 0; j < ecCount - 1; j += 1) {
      rem[j] = rem[j + 1] ^ gfMul(gen[j], factor);
    }
    rem[ecCount - 1] = gfMul(gen[ecCount - 1], factor);
  }
  return rem;
}

function buildDataCodewords(bytes, version, ecc) {
  const [ecPerBlock, numBlocks] = ECC_TABLE[ecc][version];
  const dataCapacity = TOTAL_CODEWORDS[version] - ecPerBlock * numBlocks;
  const capacityBits = dataCapacity * 8;
  const countBits = version <= 9 ? 8 : 16;

  const bits = [];
  const pushBits = (value, width) => {
    for (let i = width - 1; i >= 0; i -= 1) {
      bits.push((value >>> i) & 1);
    }
  };

  // Byte mode indicator (0100) + byte length
  pushBits(0b0100, 4);
  pushBits(bytes.length, countBits);
  for (let i = 0; i < bytes.length; i += 1) {
    pushBits(bytes[i], 8);
  }

  // Terminator (up to 4 zero bits)
  const terminatorLen = Math.min(4, capacityBits - bits.length);
  for (let i = 0; i < terminatorLen; i += 1) {
    bits.push(0);
  }

  // Pad to byte boundary
  while (bits.length % 8 !== 0) {
    bits.push(0);
  }

  // Convert bits to codewords and pad with alternating 0xEC / 0x11
  const out = new Uint8Array(dataCapacity);
  const byteCount = bits.length / 8;
  for (let i = 0; i < byteCount; i += 1) {
    let val = 0;
    for (let b = 0; b < 8; b += 1) {
      val = (val << 1) | bits[i * 8 + b];
    }
    out[i] = val;
  }

  let padToggle = 0;
  for (let i = byteCount; i < dataCapacity; i += 1) {
    out[i] = padToggle === 0 ? 0xec : 0x11;
    padToggle ^= 1;
  }

  return out;
}

function addErrorCorrectionAndInterleave(dataCodewords, version, ecc) {
  const [ecPerBlock, numBlocks] = ECC_TABLE[ecc][version];
  const totalData = dataCodewords.length;
  const shortLen = Math.floor(totalData / numBlocks);
  const numLong = totalData % numBlocks;
  const numShort = numBlocks - numLong;

  const dataBlocks = [];
  const ecBlocks = [];
  let offset = 0;

  for (let i = 0; i < numBlocks; i += 1) {
    const len = i < numShort ? shortLen : shortLen + 1;
    const block = dataCodewords.subarray(offset, offset + len);
    offset += len;
    dataBlocks.push(block);
    ecBlocks.push(rsComputeRemainder(block, ecPerBlock));
  }

  const result = new Uint8Array(TOTAL_CODEWORDS[version]);
  let pos = 0;
  const maxDataLen = numLong > 0 ? shortLen + 1 : shortLen;

  for (let col = 0; col < maxDataLen; col += 1) {
    for (let b = 0; b < numBlocks; b += 1) {
      if (col < dataBlocks[b].length) {
        result[pos++] = dataBlocks[b][col];
      }
    }
  }

  for (let col = 0; col < ecPerBlock; col += 1) {
    for (let b = 0; b < numBlocks; b += 1) {
      result[pos++] = ecBlocks[b][col];
    }
  }

  return result;
}

function createMatrix(size) {
  return Array.from({ length: size }, () => new Uint8Array(size));
}

function drawFunctionPatterns(modules, isFunction, version) {
  const size = modules.length;
  const setFn = (r, c, dark) => {
    modules[r][c] = dark ? 1 : 0;
    isFunction[r][c] = 1;
  };

  // Timing patterns
  for (let i = 0; i < size; i += 1) {
    setFn(6, i, i % 2 === 0);
    setFn(i, 6, i % 2 === 0);
  }

  // Three 7x7 finder patterns with 1-module light separator
  const drawFinder = (centerR, centerC) => {
    for (let dr = -4; dr <= 4; dr += 1) {
      for (let dc = -4; dc <= 4; dc += 1) {
        const r = centerR + dr;
        const c = centerC + dc;
        if (r < 0 || r >= size || c < 0 || c >= size) continue;
        const dist = Math.max(Math.abs(dr), Math.abs(dc));
        setFn(r, c, dist !== 2 && dist !== 4);
      }
    }
  };
  drawFinder(3, 3);
  drawFinder(3, size - 4);
  drawFinder(size - 4, 3);

  // Alignment patterns
  const alignCoords = ALIGNMENT_POSITIONS[version];
  for (let i = 0; i < alignCoords.length; i += 1) {
    for (let j = 0; j < alignCoords.length; j += 1) {
      const last = alignCoords.length - 1;
      if ((i === 0 && j === 0) || (i === 0 && j === last) || (i === last && j === 0)) {
        continue;
      }
      const cr = alignCoords[i];
      const cc = alignCoords[j];
      for (let dr = -2; dr <= 2; dr += 1) {
        for (let dc = -2; dc <= 2; dc += 1) {
          const dist = Math.max(Math.abs(dr), Math.abs(dc));
          setFn(cr + dr, cc + dc, dist !== 1);
        }
      }
    }
  }

  // Reserve format info strips (will be written after mask selection)
  drawFormatBits(modules, isFunction, 'M', 0);

  // Version info blocks for V7..V10 (ISO/IEC 18004 Annex D)
  if (version >= 7) {
    let rem = version;
    for (let i = 0; i < 12; i += 1) {
      rem = (rem << 1) ^ ((rem >>> 11) * 0x1f25);
    }
    const bits = (version << 12) | rem;
    for (let i = 0; i < 18; i += 1) {
      const dark = ((bits >>> i) & 1) !== 0;
      const a = size - 11 + (i % 3);
      const b = Math.floor(i / 3);
      setFn(a, b, dark);
      setFn(b, a, dark);
    }
  }
}

function drawFormatBits(modules, isFunction, ecc, mask) {
  const size = modules.length;
  const data = (ECC_FORMAT_BITS[ecc] << 3) | mask;
  let rem = data;
  for (let i = 0; i < 10; i += 1) {
    rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
  }
  const bits = ((data << 10) | rem) ^ 0x5412;

  const setFn = (r, c, dark) => {
    modules[r][c] = dark ? 1 : 0;
    isFunction[r][c] = 1;
  };

  // First copy around top-left finder
  for (let i = 0; i <= 5; i += 1) setFn(i, 8, ((bits >>> i) & 1) !== 0);
  setFn(7, 8, ((bits >>> 6) & 1) !== 0);
  setFn(8, 8, ((bits >>> 7) & 1) !== 0);
  setFn(8, 7, ((bits >>> 8) & 1) !== 0);
  for (let i = 9; i < 15; i += 1) setFn(8, 14 - i, ((bits >>> i) & 1) !== 0);

  // Second copy across top-right and bottom-left
  for (let i = 0; i < 8; i += 1) setFn(8, size - 1 - i, ((bits >>> i) & 1) !== 0);
  for (let i = 8; i < 15; i += 1) setFn(size - 15 + i, 8, ((bits >>> i) & 1) !== 0);

  // Fixed dark module at (4*version + 9, 8) === (size - 8, 8)
  setFn(size - 8, 8, true);
}

function drawCodewords(modules, isFunction, codewords) {
  const size = modules.length;
  let bitIndex = 0;
  const totalBits = codewords.length * 8;

  for (let right = size - 1; right >= 1; right -= 2) {
    if (right === 6) right = 5; // Skip vertical timing column
    const upward = ((right + 1) & 2) === 0;
    for (let vert = 0; vert < size; vert += 1) {
      const r = upward ? size - 1 - vert : vert;
      for (let j = 0; j < 2; j += 1) {
        const c = right - j;
        if (isFunction[r][c]) continue;
        let dark = 0;
        if (bitIndex < totalBits) {
          dark = (codewords[bitIndex >>> 3] >>> (7 - (bitIndex & 7))) & 1;
          bitIndex += 1;
        }
        modules[r][c] = dark;
      }
    }
  }
}

function maskCondition(mask, r, c) {
  switch (mask) {
    case 0:
      return (r + c) % 2 === 0;
    case 1:
      return r % 2 === 0;
    case 2:
      return c % 3 === 0;
    case 3:
      return (r + c) % 3 === 0;
    case 4:
      return (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
    case 5:
      return ((r * c) % 2) + ((r * c) % 3) === 0;
    case 6:
      return (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
    case 7:
      return (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
    default:
      return false;
  }
}

function applyMask(modules, isFunction, mask) {
  const size = modules.length;
  for (let r = 0; r < size; r += 1) {
    for (let c = 0; c < size; c += 1) {
      if (!isFunction[r][c] && maskCondition(mask, r, c)) {
        modules[r][c] ^= 1;
      }
    }
  }
}

function computePenalty(modules) {
  const size = modules.length;
  let penalty = 0;

  // Rule 1 & Rule 3 across rows and columns
  for (let r = 0; r < size; r += 1) {
    let runColor = modules[r][0];
    let runLen = 1;
    const rowRuns = [];
    if (runColor === 1) rowRuns.push(0); // Leading 0-length light run so odd indices are dark
    for (let c = 1; c < size; c += 1) {
      if (modules[r][c] === runColor) {
        runLen += 1;
      } else {
        if (runLen >= 5) penalty += 3 + (runLen - 5);
        rowRuns.push(runLen);
        runColor = modules[r][c];
        runLen = 1;
      }
    }
    if (runLen >= 5) penalty += 3 + (runLen - 5);
    rowRuns.push(runLen);
    // Check dark runs starting at odd indices (light at even indices)
    for (let i = 1; i <= rowRuns.length - 5; i += 2) {
      const u = rowRuns[i];
      if (
        u > 0 &&
        rowRuns[i + 1] === u &&
        rowRuns[i + 2] === 3 * u &&
        rowRuns[i + 3] === u &&
        rowRuns[i + 4] === u
      ) {
        const before = rowRuns[i - 1] || 0;
        const after = i + 5 < rowRuns.length ? rowRuns[i + 5] : 0;
        if (before >= 4 * u || after >= 4 * u) penalty += 40;
      }
    }
  }

  for (let c = 0; c < size; c += 1) {
    let runColor = modules[0][c];
    let runLen = 1;
    const colRuns = [];
    if (runColor === 1) colRuns.push(0);
    for (let r = 1; r < size; r += 1) {
      if (modules[r][c] === runColor) {
        runLen += 1;
      } else {
        if (runLen >= 5) penalty += 3 + (runLen - 5);
        colRuns.push(runLen);
        runColor = modules[r][c];
        runLen = 1;
      }
    }
    if (runLen >= 5) penalty += 3 + (runLen - 5);
    colRuns.push(runLen);
    for (let i = 1; i <= colRuns.length - 5; i += 2) {
      const u = colRuns[i];
      if (
        u > 0 &&
        colRuns[i + 1] === u &&
        colRuns[i + 2] === 3 * u &&
        colRuns[i + 3] === u &&
        colRuns[i + 4] === u
      ) {
        const before = colRuns[i - 1] || 0;
        const after = i + 5 < colRuns.length ? colRuns[i + 5] : 0;
        if (before >= 4 * u || after >= 4 * u) penalty += 40;
      }
    }
  }

  // Rule 2: 2x2 uniform blocks
  for (let r = 0; r < size - 1; r += 1) {
    for (let c = 0; c < size - 1; c += 1) {
      const v = modules[r][c];
      if (v === modules[r][c + 1] && v === modules[r + 1][c] && v === modules[r + 1][c + 1]) {
        penalty += 3;
      }
    }
  }

  // Rule 4: Dark/light balance
  let darkCount = 0;
  for (let r = 0; r < size; r += 1) {
    for (let c = 0; c < size; c += 1) {
      darkCount += modules[r][c];
    }
  }
  const total = size * size;
  const k = Math.floor(Math.abs(darkCount * 20 - total * 10) / total);
  penalty += k * 10;

  return penalty;
}

/**
 * Encode UTF-8 text into a QR Code matrix (auto version 1..10, Byte mode, ECC L or M).
 * @param {string} text
 * @param {{ ecc?: 'L'|'M', minVersion?: number, maxVersion?: number }} [options]
 * @returns {{ version: number, ecc: 'L'|'M', mask: number, size: number, modules: boolean[][] }}
 */
export function encodeQrMatrix(text, options = {}) {
  const bytes = UTF8_ENCODER.encode(String(text ?? ''));
  const minVer = Math.max(MIN_VERSION, options.minVersion || MIN_VERSION);
  const maxVer = Math.min(MAX_VERSION, options.maxVersion || MAX_VERSION);

  let ecc = options.ecc ? normalizeEcc(options.ecc) : 'M';
  let version = -1;

  for (let v = minVer; v <= maxVer; v += 1) {
    if (bytes.length <= getQrCapacity(v, ecc)) {
      version = v;
      break;
    }
  }

  // Auto-fallback from M to L when caller did not explicitly pin ecc='M'
  if (version === -1 && !options.ecc) {
    ecc = 'L';
    for (let v = minVer; v <= maxVer; v += 1) {
      if (bytes.length <= getQrCapacity(v, ecc)) {
        version = v;
        break;
      }
    }
  }

  if (version === -1) {
    throw new RangeError(
      `Payload (${bytes.length} bytes) exceeds QR version ${maxVer} capacity for ECC-${ecc}`,
    );
  }

  const size = 17 + version * 4;
  const dataCodewords = buildDataCodewords(bytes, version, ecc);
  const fullCodewords = addErrorCorrectionAndInterleave(dataCodewords, version, ecc);

  const modules = createMatrix(size);
  const isFunction = createMatrix(size);
  drawFunctionPatterns(modules, isFunction, version);
  drawCodewords(modules, isFunction, fullCodewords);

  let bestMask = 0;
  let bestPenalty = Number.POSITIVE_INFINITY;

  for (let mask = 0; mask < 8; mask += 1) {
    applyMask(modules, isFunction, mask);
    drawFormatBits(modules, isFunction, ecc, mask);
    const penalty = computePenalty(modules);
    if (penalty < bestPenalty) {
      bestPenalty = penalty;
      bestMask = mask;
    }
    applyMask(modules, isFunction, mask); // XOR is self-inverse
  }

  applyMask(modules, isFunction, bestMask);
  drawFormatBits(modules, isFunction, ecc, bestMask);

  return {
    version,
    ecc,
    mask: bestMask,
    size,
    modules: modules.map((row) => Array.from(row, (cell) => cell === 1)),
  };
}

function escapeXmlAttr(str) {
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/"/g, '&quot;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

/**
 * Render a scannable QR Code SVG string with a crisp 4-module quiet zone.
 * @param {string} text
 * @param {{ ecc?: 'L'|'M', margin?: number, dark?: string, light?: string, label?: string, className?: string }} [options]
 * @returns {string}
 */
export function renderQrSvg(text, options = {}) {
  const margin = Number.isInteger(options.margin) && options.margin >= 0 ? options.margin : 4;
  const dark = options.dark || '#000000';
  const light = options.light || '#FFFFFF';
  const qr = encodeQrMatrix(text, options.ecc ? { ecc: options.ecc } : {});
  const total = qr.size + margin * 2;

  const segments = [];
  for (let r = 0; r < qr.size; r += 1) {
    const row = qr.modules[r];
    let c = 0;
    while (c < qr.size) {
      if (!row[c]) {
        c += 1;
        continue;
      }
      const start = c;
      while (c < qr.size && row[c]) c += 1;
      const run = c - start;
      segments.push(`M${start + margin} ${r + margin}h${run}v1h-${run}z`);
    }
  }

  const labelAttr = options.label ? ` aria-label="${escapeXmlAttr(options.label)}"` : '';
  const classAttr = options.className ? ` class="${escapeXmlAttr(options.className)}"` : '';

  return (
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${total} ${total}"` +
    ` shape-rendering="crispEdges" role="img"${labelAttr}${classAttr}` +
    ` data-qr-version="${qr.version}" data-qr-ecc="${qr.ecc}">` +
    `<rect width="${total}" height="${total}" fill="${escapeXmlAttr(light)}"/>` +
    `<path d="${segments.join('')}" fill="${escapeXmlAttr(dark)}"/>` +
    `</svg>`
  );
}
