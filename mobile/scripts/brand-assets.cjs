/**
 * Gezgin brand assets: the app icon, adaptive icon, splash mark and favicon (P6-06).
 *
 * One geometry, drawn from DESIGN_SYSTEM section 3 (direction "Cini"): a double-ring stamp
 * holding a four-point compass star whose north point is pomegranate red. The same layer list
 * produces the PNG files (a small built-in rasterizer, no native dependency) and the SVG
 * sources, so the outputs are reproducible: `npm run brand:assets` rewrites them, and
 * src/lib/brand-assets.test.ts fails when a committed file differs from this script.
 *
 * Colors repeat the theme tokens (src/ui/theme/colors.ts); the test checks that they match.
 */
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

/** Theme token values used by the artwork (verified against colors.ts by the test). */
const PALETTE = {
  canvas: '#F2F6F6',
  primary: '#0A5C7A',
  primarySoft: '#D6E9EF',
  accent: '#C23B4E',
  inverse: '#0F2A33',
  white: '#FFFFFF',
};

const GRID = 1024;
const CENTER = GRID / 2;

// Geometry in a 1024 grid, centered on (512, 512).
const OUTER_RING = { outer: 354, inner: 326 };
const INNER_RING = { outer: 296, inner: 286 };
const STAR_TIP = 232;
const STAR_WAIST = 46; // coordinate of the inner vertices on both axes
const DOT_RADIUS = 26;

function hexToRgb(hex) {
  const value = hex.replace('#', '');
  return [0, 2, 4].map((offset) => parseInt(value.slice(offset, offset + 2), 16));
}

/** The starred mark. `colors` = { ring, ring2, star, north, dot? }; `scale` shrinks it (adaptive safe zone). */
function mark(colors, scale = 1) {
  const c = (n) => n * scale;
  const layers = [
    {
      type: 'ring',
      cx: CENTER,
      cy: CENTER,
      outer: c(OUTER_RING.outer),
      inner: c(OUTER_RING.inner),
      color: colors.ring,
    },
    {
      type: 'ring',
      cx: CENTER,
      cy: CENTER,
      outer: c(INNER_RING.outer),
      inner: c(INNER_RING.inner),
      color: colors.ring2 ?? colors.ring,
    },
  ];
  const p = (x, y) => [CENTER + c(x), CENTER + c(y)];
  const w = STAR_WAIST;
  const t = STAR_TIP;
  layers.push({
    type: 'polygon',
    color: colors.star,
    points: [p(0, -t), p(w, -w), p(t, 0), p(w, w), p(0, t), p(-w, w), p(-t, 0), p(-w, -w)],
  });
  layers.push({
    type: 'polygon',
    color: colors.north,
    points: [p(0, -t), p(w, -w), p(0, 0), p(-w, -w)],
  });
  if (colors.dot) {
    layers.push({ type: 'circle', cx: CENTER, cy: CENTER, r: c(DOT_RADIUS), color: colors.dot });
  }
  return layers;
}

const background = (color) => [{ type: 'rect', color }];

/** Every generated file: output path (relative to mobile/), pixel size and layers. */
const ASSETS = [
  {
    file: 'assets/images/icon.png',
    size: 1024,
    layers: [
      ...background(PALETTE.primary),
      ...mark({
        ring: PALETTE.white,
        ring2: PALETTE.primarySoft,
        star: PALETTE.white,
        north: PALETTE.accent,
        dot: PALETTE.primary,
      }),
    ],
  },
  {
    // iOS 18 dark appearance of the home-screen icon.
    file: 'assets/images/icon-dark.png',
    size: 1024,
    layers: [
      ...background(PALETTE.inverse),
      ...mark({
        ring: PALETTE.primarySoft,
        ring2: PALETTE.primary,
        star: PALETTE.white,
        north: PALETTE.accent,
        dot: PALETTE.inverse,
      }),
    ],
  },
  {
    // iOS 18 tinted appearance: the system recolors the luminance, so it is grayscale on black.
    file: 'assets/images/icon-tinted.png',
    size: 1024,
    layers: [
      ...background('#000000'),
      ...mark({
        ring: '#FFFFFF',
        ring2: '#BFBFBF',
        star: '#FFFFFF',
        north: '#8C8C8C',
        dot: '#000000',
      }),
    ],
  },
  {
    // Adaptive icon foreground: transparent, content kept inside the 66 percent safe zone.
    file: 'assets/images/android-icon-foreground.png',
    size: 1024,
    layers: mark(
      {
        ring: PALETTE.white,
        ring2: PALETTE.primarySoft,
        star: PALETTE.white,
        north: PALETTE.accent,
        dot: PALETTE.primary,
      },
      0.8,
    ),
  },
  {
    file: 'assets/images/android-icon-background.png',
    size: 1024,
    layers: background(PALETTE.primary),
  },
  {
    // Android 13 themed icon: only the alpha channel is used, so every part is the same color.
    file: 'assets/images/android-icon-monochrome.png',
    size: 1024,
    layers: mark({ ring: '#000000', ring2: '#000000', star: '#000000', north: '#000000' }, 0.8),
  },
  {
    // Splash mark on the canvas color (light).
    file: 'assets/images/splash-icon.png',
    size: 1024,
    layers: mark({
      ring: PALETTE.primary,
      ring2: PALETTE.primary,
      star: PALETTE.primary,
      north: PALETTE.accent,
    }),
  },
  {
    // Splash mark for the dark appearance (on the inverse color).
    file: 'assets/images/splash-icon-dark.png',
    size: 1024,
    layers: mark({
      ring: PALETTE.primarySoft,
      ring2: PALETTE.primarySoft,
      star: PALETTE.white,
      north: PALETTE.accent,
    }),
  },
  {
    // Android status-bar icon for notifications: white shapes, alpha only (the system tints it).
    file: 'assets/images/notification-icon.png',
    size: 96,
    layers: mark({ ring: '#FFFFFF', ring2: '#FFFFFF', star: '#FFFFFF', north: '#FFFFFF' }, 0.95),
  },
  {
    file: 'assets/images/favicon.png',
    size: 96,
    layers: [
      ...background(PALETTE.primary),
      ...mark({
        ring: PALETTE.white,
        ring2: PALETTE.white,
        star: PALETTE.white,
        north: PALETTE.accent,
      }),
    ],
  },
];

// ---------------------------------------------------------------------------------------------
// Rasterizer: 4 x 4 supersampling, source-over compositing, straight RGBA output.
// ---------------------------------------------------------------------------------------------

function prepare(layer) {
  const [r, g, b] = hexToRgb(layer.color);
  const base = { ...layer, rgb: [r, g, b] };
  if (layer.type === 'ring') return { ...base, o2: layer.outer ** 2, i2: layer.inner ** 2 };
  if (layer.type === 'circle') return { ...base, r2: layer.r ** 2 };
  if (layer.type === 'polygon') {
    const xs = layer.points.map((point) => point[0]);
    const ys = layer.points.map((point) => point[1]);
    return { ...base, box: [Math.min(...xs), Math.min(...ys), Math.max(...xs), Math.max(...ys)] };
  }
  return base;
}

function covers(layer, x, y) {
  switch (layer.type) {
    case 'rect':
      return true;
    case 'circle':
      return (x - layer.cx) ** 2 + (y - layer.cy) ** 2 <= layer.r2;
    case 'ring': {
      const d = (x - layer.cx) ** 2 + (y - layer.cy) ** 2;
      return d <= layer.o2 && d >= layer.i2;
    }
    case 'polygon': {
      const [x0, y0, x1, y1] = layer.box;
      if (x < x0 || x > x1 || y < y0 || y > y1) return false;
      let inside = false;
      const pts = layer.points;
      for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
        const [xi, yi] = pts[i];
        const [xj, yj] = pts[j];
        if (yi > y !== yj > y && x < ((xj - xi) * (y - yi)) / (yj - yi) + xi) inside = !inside;
      }
      return inside;
    }
    default:
      return false;
  }
}

/** Renders the layers to straight RGBA pixels (`Uint8Array` of size * size * 4). */
function render(layers, size) {
  const prepared = layers.map(prepare);
  const pixels = new Uint8Array(size * size * 4);
  const factor = GRID / size;
  const steps = 4;
  const total = steps * steps;
  for (let py = 0; py < size; py++) {
    for (let px = 0; px < size; px++) {
      let sr = 0;
      let sg = 0;
      let sb = 0;
      let sa = 0;
      for (let sy = 0; sy < steps; sy++) {
        for (let sx = 0; sx < steps; sx++) {
          const x = (px + (sx + 0.5) / steps) * factor;
          const y = (py + (sy + 0.5) / steps) * factor;
          // Topmost covering layer wins: every layer is opaque, so no blending is needed per sample.
          for (let i = prepared.length - 1; i >= 0; i--) {
            if (covers(prepared[i], x, y)) {
              sr += prepared[i].rgb[0];
              sg += prepared[i].rgb[1];
              sb += prepared[i].rgb[2];
              sa += 1;
              break;
            }
          }
        }
      }
      const at = (py * size + px) * 4;
      if (sa > 0) {
        pixels[at] = Math.round(sr / sa);
        pixels[at + 1] = Math.round(sg / sa);
        pixels[at + 2] = Math.round(sb / sa);
        pixels[at + 3] = Math.round((sa / total) * 255);
      }
    }
  }
  return pixels;
}

// ---------------------------------------------------------------------------------------------
// PNG encode and decode (8-bit RGBA, filter 0 only).
// ---------------------------------------------------------------------------------------------

const CRC_TABLE = (() => {
  const table = new Int32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    table[n] = c;
  }
  return table;
})();

function crc32(buffer) {
  let crc = -1;
  for (const byte of buffer) crc = CRC_TABLE[(crc ^ byte) & 0xff] ^ (crc >>> 8);
  return (crc ^ -1) >>> 0;
}

function chunk(type, data) {
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(body));
  return Buffer.concat([length, body, crc]);
}

function encodePng(pixels, size) {
  const header = Buffer.alloc(13);
  header.writeUInt32BE(size, 0);
  header.writeUInt32BE(size, 4);
  header[8] = 8; // bit depth
  header[9] = 6; // RGBA
  const stride = size * 4;
  const raw = Buffer.alloc((stride + 1) * size);
  for (let y = 0; y < size; y++) {
    raw[y * (stride + 1)] = 0;
    Buffer.from(pixels.buffer, pixels.byteOffset + y * stride, stride).copy(
      raw,
      y * (stride + 1) + 1,
    );
  }
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', header),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

/** Decodes a PNG written by `encodePng` (RGBA, filter 0). Returns { size, pixels } or throws. */
function decodePng(buffer) {
  let offset = 8;
  let size = 0;
  const parts = [];
  while (offset < buffer.length) {
    const length = buffer.readUInt32BE(offset);
    const type = buffer.toString('ascii', offset + 4, offset + 8);
    const data = buffer.subarray(offset + 8, offset + 8 + length);
    if (type === 'IHDR') {
      size = data.readUInt32BE(0);
      if (data[8] !== 8 || data[9] !== 6)
        throw new Error('Only 8-bit RGBA PNG files are supported.');
    }
    if (type === 'IDAT') parts.push(data);
    offset += 12 + length;
  }
  const raw = zlib.inflateSync(Buffer.concat(parts));
  const stride = size * 4;
  const pixels = new Uint8Array(size * stride);
  for (let y = 0; y < size; y++) {
    if (raw[y * (stride + 1)] !== 0) throw new Error('Only filter 0 rows are supported.');
    raw.copy(pixels, y * stride, y * (stride + 1) + 1, (y + 1) * (stride + 1));
  }
  return { size, pixels };
}

/** Reads width and height from any PNG header. */
function pngSize(buffer) {
  return { width: buffer.readUInt32BE(16), height: buffer.readUInt32BE(20) };
}

// ---------------------------------------------------------------------------------------------
// SVG sources (documentation of the artwork; the PNG files are what the app uses).
// ---------------------------------------------------------------------------------------------

function toSvg(layers) {
  const round = (n) => Math.round(n * 100) / 100;
  const body = layers
    .map((layer) => {
      switch (layer.type) {
        case 'rect':
          return `  <rect width="${GRID}" height="${GRID}" fill="${layer.color}"/>`;
        case 'circle':
          return `  <circle cx="${layer.cx}" cy="${layer.cy}" r="${round(layer.r)}" fill="${layer.color}"/>`;
        case 'ring': {
          const circle = (r) =>
            `M${layer.cx - r} ${layer.cy}a${r} ${r} 0 1 0 ${2 * r} 0a${r} ${r} 0 1 0 ${-2 * r} 0z`;
          return `  <path fill-rule="evenodd" fill="${layer.color}" d="${circle(round(layer.outer))}${circle(round(layer.inner))}"/>`;
        }
        case 'polygon':
          return `  <polygon points="${layer.points.map(([x, y]) => `${round(x)},${round(y)}`).join(' ')}" fill="${layer.color}"/>`;
        default:
          return '';
      }
    })
    .join('\n');
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${GRID} ${GRID}" width="${GRID}" height="${GRID}">\n${body}\n</svg>\n`;
}

function svgFile(asset) {
  return asset.file.replace('assets/images/', 'assets/brand/').replace(/\.png$/, '.svg');
}

function writeAll(root) {
  for (const asset of ASSETS) {
    const png = path.join(root, asset.file);
    const svg = path.join(root, svgFile(asset));
    fs.mkdirSync(path.dirname(png), { recursive: true });
    fs.mkdirSync(path.dirname(svg), { recursive: true });
    fs.writeFileSync(png, encodePng(render(asset.layers, asset.size), asset.size));
    fs.writeFileSync(svg, toSvg(asset.layers));
    console.log(`wrote ${asset.file} and ${svgFile(asset)}`);
  }
}

module.exports = {
  PALETTE,
  ASSETS,
  render,
  encodePng,
  decodePng,
  pngSize,
  toSvg,
  svgFile,
  writeAll,
};

if (require.main === module) {
  writeAll(path.join(__dirname, '..'));
}
