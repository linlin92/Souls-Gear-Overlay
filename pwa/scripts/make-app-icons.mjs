// One-off generator for flat app icons (dark bg + Mythic gold tile). Output is committed.
import { deflateSync } from 'node:zlib'
import { writeFileSync } from 'node:fs'
function crc(buf) { let c, crc = ~0; for (const b of buf) { c = (crc ^ b) & 255; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; crc = (crc >>> 8) ^ c } return ~crc >>> 0 }
function chunk(t, d) { const b = Buffer.alloc(12 + d.length); b.writeUInt32BE(d.length, 0); b.write(t, 4); d.copy(b, 8); b.writeUInt32BE(crc(b.subarray(4, 8 + d.length)), 8 + d.length); return b }
function png(n) {
  const raw = Buffer.alloc((n * 3 + 1) * n)
  const m = n * 0.18, r = n * 0.14
  for (let y = 0; y < n; y++) { raw[y * (n * 3 + 1)] = 0
    for (let x = 0; x < n; x++) {
      const dx = Math.max(m - x, 0, x - (n - 1 - m)), dy = Math.max(m - y, 0, y - (n - 1 - m))
      const inside = Math.hypot(dx, dy) <= r && x >= m - r && x <= n - m + r
      const edge = inside && Math.hypot(dx, dy) > r - n * 0.025
      const t = y / n
      const c = !inside ? [14, 17, 23] : edge ? [255, 232, 153] : [242 - 44 * t, 201 - 62 * t, 76 - 53 * t].map(Math.round)
      raw.set(c, y * (n * 3 + 1) + 1 + x * 3)
    } }
  const ih = Buffer.alloc(13); ih.writeUInt32BE(n, 0); ih.writeUInt32BE(n, 4); ih[8] = 8; ih[9] = 2
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ih), chunk('IDAT', deflateSync(raw)), chunk('IEND', Buffer.alloc(0))])
}
for (const [f, n] of [['app-192', 192], ['app-512', 512], ['apple-touch-icon', 180]]) writeFileSync(`public/icons/${f}.png`, png(n))
