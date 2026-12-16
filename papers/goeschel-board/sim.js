// 2D rigid-disc simulation of the Pareto Galton board (pitch units: 1 = 0.5 in; g = 25 => time scale sqrt(25/772)).
// Balls are poured at the inlet: FEED = steady balls per real second, or BURST balls every PERIOD real seconds.
// NOBB=1 switches off ball-ball contact (one-ball-at-a-time physics). A ball that barely moves for 3 sim-s counts as a jam
// and the board is 'tapped' (small random kicks), as a person would do.
// usage: GEOM=board.json R=0.177 FEED=10 node sim.js <N> <seed>
const fs = require('fs');
const G = JSON.parse(fs.readFileSync(process.env.GEOM));
const r = +process.env.R, N = +process.argv[2] || 1000;
const E = process.env; const g = 25, dt = 1 / 600, ePeg = +(E.EPEG || 0.2), eWall = +(E.EWALL || 0.15), eBall = 0.3, fric = +(E.FRIC || 0.6), rough = +(E.ROUGH || 0.08);
function mulberry32(a) { return function () { a |= 0; a = a + 0x6D2B79F5 | 0; let t = Math.imul(a ^ a >>> 15, 1 | a); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; }; }
const rng = mulberry32(+process.argv[3] || 1);
const [bx0, by0, bx1, by1] = G.bounds, cell = 0.5;
const gw = Math.ceil((bx1 - bx0) / cell) + 2, gh = Math.ceil((by1 - by0) / cell) + 2;
const grid = Array.from({ length: gw * gh }, () => ({ p: [], s: [] }));
const pad = r + 0.2;
function add(x1, y1, x2, y2, fn) {
  const a = Math.max(0, Math.floor((Math.min(x1, x2) - pad - bx0) / cell)), b = Math.min(gw - 1, Math.floor((Math.max(x1, x2) + pad - bx0) / cell));
  const c = Math.max(0, Math.floor((Math.min(y1, y2) - pad - by0) / cell)), d = Math.min(gh - 1, Math.floor((Math.max(y1, y2) + pad - by0) / cell));
  for (let i = a; i <= b; i++) for (let j = c; j <= d; j++) fn(grid[j * gw + i]);
}
G.pegs.forEach((p, i) => add(p[0] - p[2], p[1] - p[2], p[0] + p[2], p[1] + p[2], c => c.p.push(i)));
G.segs.forEach((s, i) => { const L = Math.hypot(s[2] - s[0], s[3] - s[1]), m = Math.max(1, Math.ceil(L / (cell * 0.5)));
  for (let t = 0; t <= m; t++) { const x = s[0] + (s[2] - s[0]) * t / m, y = s[1] + (s[3] - s[1]) * t / m; add(x, y, x, y, c => { if (c.s[c.s.length - 1] !== i) c.s.push(i); }); } });
for (const c of grid) c.s = [...new Set(c.s)];
function collide(b, nx, ny, pen, e) {
  b.x += nx * pen; b.y += ny * pen;
  if ((b.vx * nx + b.vy * ny) < -0.6) { const u = rng() + rng() + rng() - 1.5, a = u * 2 * rough, c = Math.cos(a), s = Math.sin(a); const n2x = nx * c - ny * s, n2y = nx * s + ny * c; nx = n2x; ny = n2y; }
  const vn = b.vx * nx + b.vy * ny;
  if (vn < 0) { const tx = -ny, ty = nx; let vt = b.vx * tx + b.vy * ty; const vn2 = vn < -0.6 ? -e * vn : 0; if (vn < -0.6) vt *= fric; b.vx = vn2 * nx + vt * tx; b.vy = vn2 * ny + vt * ty; }
}
function statics(b) {
  const i = Math.floor((b.x - bx0) / cell), j = Math.floor((b.y - by0) / cell);
  if (i < 0 || j < 0 || i >= gw || j >= gh) { b.gone = true; b.esc = true; return; }
  const c = grid[j * gw + i];
  for (const k of c.p) { const p = G.pegs[k]; const dx = b.x - p[0], dy = b.y - p[1], m = r + p[2], d2 = dx * dx + dy * dy; if (d2 < m * m) { const d = Math.sqrt(d2) || 1e-9; collide(b, dx / d, dy / d, m - d, ePeg); } }
  for (const k of c.s) { const s = G.segs[k]; const ex = s[2] - s[0], ey = s[3] - s[1]; let t = ((b.x - s[0]) * ex + (b.y - s[1]) * ey) / (ex * ex + ey * ey); t = t < 0 ? 0 : t > 1 ? 1 : t;
    const qx = s[0] + t * ex, qy = s[1] + t * ey, dx = b.x - qx, dy = b.y - qy, d2 = dx * dx + dy * dy; if (d2 < r * r) { const d = Math.sqrt(d2) || 1e-9; collide(b, dx / d, dy / d, r - d, eWall); } }
}
const lineY = (p, q, x) => p[1] + (x - p[0]) * (q[1] - p[1]) / (q[0] - p[0]);
function binOf(b) {
  const k = Math.floor(b.x / G.sx); if (k < 0 || k > G.ns) return -1;
  if (k === G.ns) return b.y < -G.ns * G.sy - 0.5 ? k : -1;
  const c = G.cols[k]; if (b.y > c.knife[1] - 0.6) return -1;
  if (b.x < c.knife[0]) return k;
  return b.y < lineY(c.knife, c.end, b.x) - 0.9 ? k : -1;
}
function inPoly(x, y, poly) { let ins = false; for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) { const [xi, yi] = poly[i], [xj, yj] = poly[j]; if (((yi > y) !== (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi)) ins = !ins; } return ins; }


const RP = G.reservoir, xs = RP.map(p => p[0]), ys = RP.map(p => p[1]);
const FEED = +(process.env.FEED || 10), BURST = +(process.env.BURST || 0), PERIOD = +(process.env.PERIOD || 4), NOBB = !!process.env.NOBB;
const simPerReal = 1 / Math.sqrt(25 / (386 / 0.5));
const balls = []; let fed = 0, acc = 0, phase = -1, burstLeft = 0;
function spawn() { for (let tries = 0; tries < 200; tries++) {
  const x = Math.min(...xs) + rng() * (Math.max(...xs) - Math.min(...xs)), y = Math.min(...ys) + rng() * (Math.max(...ys) - Math.min(...ys));
  if (!inPoly(x, y, RP)) continue;
  if (!NOBB && balls.some(b => !b.gone && (b.x - x) ** 2 + (b.y - y) ** 2 < (2.05 * r) ** 2)) continue;
  balls.push({ x, y, vx: 0, vy: 0, gone: false, still: 0 }); fed++; return true; } return false; }
let t = 0, taps = 0; const counts = new Array(G.ns + 1).fill(0), jamAt = {};
const bcell = 2 * r * 1.05, bw = Math.ceil((bx1 - bx0) / bcell) + 2, bh = Math.ceil((by1 - by0) / bcell) + 2;
const head = new Int32Array(bw * bh), next = new Int32Array(N + 10);
let maxInStage0 = 0;
while (true) {
  if (fed < N) {
    if (BURST) { const ph = Math.floor(t / (PERIOD * simPerReal)); if (ph !== phase) { phase = ph; burstLeft = BURST; }
      while (burstLeft > 0 && fed < N && spawn()) burstLeft--; }
    else { acc += FEED / simPerReal * dt; while (acc >= 1 && fed < N) { if (!spawn()) break; acc -= 1; } }
  }
  let active = 0;
  for (const b of balls) { if (b.gone) continue; active++; b.vy -= g * dt; b.x += b.vx * dt; b.y += b.vy * dt; statics(b); }
  if (!active && fed >= N) break;
  if (!NOBB) {
    head.fill(-1);
    balls.forEach((b, i) => { if (b.gone) return; const ci = Math.floor((b.x - bx0) / bcell), cj = Math.floor((b.y - by0) / bcell); const k = cj * bw + ci; next[i] = head[k]; head[k] = i; b.ci = ci; b.cj = cj; });
    for (let i = 0; i < balls.length; i++) { const a = balls[i]; if (a.gone) continue;
      for (let di = -1; di <= 1; di++) for (let dj = -1; dj <= 1; dj++) { let j = head[(a.cj + dj) * bw + a.ci + di]; while (j >= 0) { if (j > i) { const b = balls[j];
        const dx = b.x - a.x, dy = b.y - a.y, d2 = dx * dx + dy * dy, m = 2 * r;
        if (d2 < m * m && d2 > 1e-12) { const d = Math.sqrt(d2), nx = dx / d, ny = dy / d, pen = (m - d) / 2;
          a.x -= nx * pen; a.y -= ny * pen; b.x += nx * pen; b.y += ny * pen;
          const vn = (b.vx - a.vx) * nx + (b.vy - a.vy) * ny;
          if (vn < 0) { const J = vn < -0.6 ? (1 + eBall) * vn / 2 : vn / 2; a.vx += J * nx; a.vy += J * ny; b.vx -= J * nx; b.vy -= J * ny; } } }
        j = next[j]; } } }
  }
  let inStage0 = 0, stuck = null;
  for (const b of balls) { if (b.gone) continue;
    const k = binOf(b); if (k >= 0) { b.gone = true; counts[k]++; continue; }
    if (b.x > 0 && b.x < G.w && b.y > G.cols[0].knife[1] && b.y < 1) inStage0++;
    b.still = Math.hypot(b.vx, b.vy) < 0.4 ? b.still + dt : 0; if (b.still > 3 && !stuck) stuck = b; }
  maxInStage0 = Math.max(maxInStage0, inStage0);
  if (stuck) { taps++; const x = stuck.x * 0.5, y = stuck.y * 0.5;
    const where = (y > 3.4 && x > -0.4) ? 'shelf' : (y > 2.3 && x < -0.2 && x > -1.6) ? 'neck' : (y > 0.1 && x < 0.3) ? 'launch' : 'stage' + Math.max(0, Math.floor(x / 3.25));
    jamAt[where] = (jamAt[where] || 0) + 1;
    for (const b of balls) if (!b.gone) { b.still = 0; b.vx += (rng() - 0.5) * 2; b.vy += (rng() - 0.5) * 2; } }
  t += dt;
  if (t > 2e5) break;
}
let st = 0, tr = 0; const hz = [];
for (let k = 0; k < G.ns; k++) { const reach = counts.slice(k).reduce((a, c) => a + c, 0); hz.push([counts[k], reach]); st += counts[k]; tr += reach; }
const p = st / tr; let chi = 0; for (const [s_, tt] of hz) if (tt >= 20) chi += (s_ - tt * p) ** 2 / (tt * p * (1 - p));
console.log(JSON.stringify({ N: fed, left: balls.filter(b => !b.gone).length, escaped: balls.filter(b => b.esc).length, jams: taps, jamAt,
  realSec: +(t / simPerReal).toFixed(1), maxBallsInStage0: maxInStage0, counts, p: +p.toFixed(4),
  alpha: +(Math.log(1 / (1 - p)) / Math.log(2 ** (1 / 1.16))).toFixed(3), hazards: hz.map(([s_, tt]) => +(s_ / tt).toFixed(3)), chi2: +chi.toFixed(2) }));
