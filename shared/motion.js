// Lift Log motion figure engine (web). Kotlin twin: composeApp/.../ui/Motion.kt — keep the two in step.
// Patterns and name rules come from shared/motion.json (built by tools/motion_gen.py).
// moFrame(pattern, u, eq) returns draw ops in a 240x220 box: [kind, ...] where kind is
// 'l' line [x1,y1,x2,y2,width,colour], 'c' circle [x,y,r,colour], 'r' rect [x,y,w,h,colour].
// Colours are role letters: b body, d far limb, e equipment, g background.
const MO_L = {T: 62, UA: 34, FA: 32, TH: 46, SH: 44, FT: 11};
function moP(a, d, l) { const r = d * Math.PI / 180; return [a[0] + Math.cos(r) * l, a[1] + Math.sin(r) * l]; }
function moAng(a, b) { return Math.atan2(b[1] - a[1], b[0] - a[0]) * 180 / Math.PI; }
function moLerp(a, b, w) { return a + (b - a) * w; }
function moLp(a, b, w) { return [moLerp(a[0], b[0], w), moLerp(a[1], b[1], w)]; }
function moIk(a, b, l1, l2, pref) {
  let dx = b[0] - a[0], dy = b[1] - a[1], d = Math.hypot(dx, dy);
  if (d < 0.001) return [a[0] + l1, a[1]];
  const dc = Math.max(Math.abs(l1 - l2) + 0.01, Math.min(d, l1 + l2 - 0.01));
  const an = Math.atan2(dy, dx), c = Math.acos(Math.max(-1, Math.min(1, (l1 * l1 + dc * dc - l2 * l2) / (2 * l1 * dc))));
  const p1 = [a[0] + Math.cos(an + c) * l1, a[1] + Math.sin(an + c) * l1], p2 = [a[0] + Math.cos(an - c) * l1, a[1] + Math.sin(an - c) * l1];
  const k = pref === 'u' ? (p => -p[1]) : pref === 'f' ? (p => p[0]) : pref === 'b' ? (p => -p[0]) : (p => p[1]);
  return k(p1) >= k(p2) ? p1 : p2;
}
function moEase(x) { return x < .5 ? 2 * x * x : 1 - Math.pow(-2 * x + 2, 2) / 2; }
// Which two keyframes and how far between them, for phase u in [0,1).
function moSeg(P, u) {
  const n = P.k.length;
  if (n === 1) return [0, 0, 0];
  if (P.loop) { const x = u * n, i = Math.floor(x) % n; return [i, (i + 1) % n, x - Math.floor(x)]; }
  const hold = 0.1, segs = n - 1, run = (1 - 2 * hold) / 2;
  if (u < hold) return [0, 1, 0];
  if (u < hold + run) { const x = (u - hold) / run * segs, i = Math.min(segs - 1, Math.floor(x)); return [i, i + 1, moEase(x - i)]; }
  if (u < 2 * hold + run) return [segs - 1, segs, 1];
  const x = (u - 2 * hold - run) / run * segs, i = Math.min(segs - 1, Math.floor(x));
  return [segs - i, segs - i - 1, moEase(x - i)];
}
const MO_EQ = {Barbell: 'bar', 'EZ Bar': 'bar', 'Smith Machine': 'smith', Dumbbell: 'db', Kettlebell: 'kb', Cable: 'cable', Band: 'band', 'Medicine Ball': 'ball', Machine: 'handle'};
function moHold(mode, front, s, B) {
  // Returns {h:[x,y]} or {a:[ua,fa]}, plus bar point for the near side.
  const t = B.t, sh = B.sh0, sgn = s ? -1 : 1;
  if (front) {
    const sp = B.shs[s];
    if (mode === 'over') return {a: [-76, -84]};
    if (mode === 'back' || mode === 'chest') return {h: [sp[0] + sgn * 12, sp[1] + (mode === 'chest' ? 12 : -2)]};
    if (mode === 'hips') return {h: [B.hips[s][0] + sgn * 8, B.hips[s][1] - 4]};
    if (mode === 'front') return {a: [70, 70]};
    return {a: [94, 91]};
  }
  switch (mode) {
    case 'back': { const bar = moP(moP(sh, t - 90, 8), t, -3); return {h: moP(moP(sh, t - 90, 13), t, 2), bar}; }
    case 'chest': { const bar = moP(moP(sh, t + 90, 14), t, -7); return {h: bar, bar}; }
    case 'front': return {a: [t + 90, t + 90]};
    case 'over': return {a: [-93, -92]};
    case 'head': return {h: moP(B.head, t - 90, 3)};
    case 'hips': return {h: moP(moP(B.hip, t, 14), t + 90, 6)};
    case 'lap': { const bar = moP(B.hip, t + 90, 13); return {h: bar, bar}; }
    case 'cross': return {h: moP(moP(sh, t + 90, 9), t, -15)};
    default: return {a: [92, 90]};
  }
}
function moFrame(P, u, equip, opt) {
  opt = opt || {};
  const front = P.v === 'f', L = MO_L;
  const [ia, ib, w] = moSeg(P, u), A = P.k[ia], Bk = P.k[ib];
  const num = (k, d) => moLerp(A[k] ?? d, Bk[k] ?? d, w);
  const B = {};
  B.hip = moLp(A.hip, Bk.hip, w); B.t = num('t', -90);
  B.sh0 = moP(B.hip, B.t, L.T); B.sh = [B.sh0[0], B.sh0[1] - num('sy', 0)];
  B.head = moP(B.sh0, B.t + num('n', 0), front ? 17 : 15);
  const ts = num('ts', 1), as = [0, 1].map(s => moLerp((A.as || [1, 1])[s], (Bk.as || [1, 1])[s], w));
  if (front) {
    B.shs = [moP(B.sh, B.t + 90, 15), moP(B.sh, B.t - 90, 15)];
    B.hips = [moP(B.hip, B.t + 90, 8), moP(B.hip, B.t - 90, 8)];
  } else { B.shs = [B.sh, B.sh]; B.hips = [B.hip, B.hip]; }
  const mir = (p, s) => (front && s) ? [2 * B.hip[0] - p[0], p[1]] : p;
  const mirA = (a, s) => (front && s) ? 180 - a : a;
  const prefS = (p, s) => (front && s) ? ({f: 'b', b: 'f'}[p] || p) : p;
  const kn = P.kn || ['f', 'f'], el = P.el || ['d', 'd'];
  const legs = [], arms = [];
  let bar = null;
  for (let s = 0; s < 2; s++) {
    // Legs
    const hp = B.hips[s], th = L.TH * ts;
    let knee, ankle;
    if (A.l && Bk.l) {
      const a0 = mirA(moLerp(A.l[s][0], Bk.l[s][0], w), s), a1 = mirA(moLerp(A.l[s][1], Bk.l[s][1], w), s);
      knee = moP(hp, a0, th); ankle = moP(knee, a1, L.SH);
    } else {
      const tg = k => k.f ? mir(k.f[s], s) : (() => { const kk = moP(hp, mirA(k.l[s][0], s), th); return moP(kk, mirA(k.l[s][1], s), L.SH); })();
      const target = moLp(tg(A), tg(Bk), w);
      knee = moIk(hp, target, th, L.SH, prefS(kn[s], s));
      ankle = moP(knee, moAng(knee, target), L.SH);
    }
    const fd = (A.fd && Bk.fd) ? moLerp(A.fd[s], Bk.fd[s], w) : moAng(knee, ankle) - 90;
    legs.push({hp, knee, ankle, toe: front ? null : moP(ankle, fd, L.FT)});
    // Arms
    const sp = B.shs[s], ua = L.UA * as[s], fa = L.FA * as[s];
    const armOf = k => {
      if (k.a) return {a: (front && s) ? [mirA(k.a[s][0], 1), mirA(k.a[s][1], 1)] : k.a[s]};
      if (k.h) return {h: mir(k.h[s], s)};
      const r = moHold(k.ho || P.hold || 'side', front, s, B);
      if (r.a && front && s) r.a = [mirA(r.a[0], 1), mirA(r.a[1], 1)];
      else if (r.a && front) r.a = r.a.slice();
      if (r.bar && s === 0) r.bar0 = r.bar;
      return r;
    };
    const ra = armOf(A), rb = armOf(Bk);
    if (s === 0 && ra.bar0 && rb.bar0) bar = moLp(ra.bar0, rb.bar0, w);
    else if (s === 0 && (ra.bar0 || rb.bar0)) bar = null;
    let elb, hand;
    if (ra.a && rb.a) {
      const a0 = moLerp(ra.a[0], rb.a[0], w), a1 = moLerp(ra.a[1], rb.a[1], w);
      elb = moP(sp, a0, ua); hand = moP(elb, a1, fa);
    } else {
      const tg = r => r.h || moP(moP(sp, r.a[0], ua), r.a[1], fa);
      const target = moLp(tg(ra), tg(rb), w);
      elb = moIk(sp, target, ua, fa, prefS(el[s], s));
      hand = moP(elb, moAng(elb, target), fa);
    }
    arms.push({sp, elb, hand});
  }
  // Ops
  const ops = [], E = 'e';
  const joint = j => ({hip: B.hip, sh: B.sh, head: B.head, k0: legs[0].knee, k1: legs[1].knee, f0: legs[0].ankle, f1: legs[1].ankle,
    e0: arms[0].elb, e1: arms[1].elb, h0: arms[0].hand, h1: arms[1].hand})[j];
  const scene = list => (list || []).forEach(it => {
    const [k, ...a] = it;
    if (k === 'r') ops.push(['r', a[0], a[1], a[2], a[3], E]);
    else if (k === 'l') ops.push(['l', a[0], a[1], a[2], a[3], a[4], E]);
    else if (k === 'c') ops.push(['c', a[0], a[1], a[2], E]);
    else if (k === 'at') { const p = joint(a[0]); ops.push(['r', p[0] + a[1] - a[3] / 2, p[1] + a[2] - a[4] / 2, a[3], a[4], E]); }
    else if (k === 'atc') { const p = joint(a[0]); ops.push(['c', p[0] + a[1], p[1] + a[2], a[3], E]); }
    else if (k === 'atl') { const p = joint(a[0]), q = moP(p, a[1], a[2] / 2), r = moP(p, a[1], -a[2] / 2); ops.push(['l', r[0], r[1], q[0], q[1], a[3], E]); }
  });
  if (!P.nofl) ops.push(['r', 8, 207, 224, 3, E]);
  const prop = opt.prop || P.prop || MO_EQ[equip] || 'none';
  const cab = P.cab || [214, 196];
  if (prop === 'smith' && bar) ops.push(['l', bar[0], 6, bar[0], 207, 2, E]);
  if (prop === 'smith' && !bar) ops.push(['l', arms[0].hand[0], 6, arms[0].hand[0], 207, 2, E]);
  if (prop === 'cable') {
    const pts = front ? [cab, [2 * B.hip[0] - cab[0], cab[1]]] : [cab];
    pts.forEach(c => { ops.push(['l', c[0], c[1] < 110 ? 2 : c[1], c[0], c[1] < 110 ? c[1] : 207, 3, E]); ops.push(['c', c[0], c[1], 5, E]); });
  }
  scene(P.sc);
  const limb = (a, b, wd, c, o) => { if (o) ops.push(['l', a[0], a[1], b[0], b[1], wd + 4, 'g']); ops.push(['l', a[0], a[1], b[0], b[1], wd, c]); };
  const drawLeg = (g, c, o) => { limb(g.hp, g.knee, 12, c, o); limb(g.knee, g.ankle, 11, c, o); if (g.toe) limb(g.ankle, g.toe, 7, c); else ops.push(['c', g.ankle[0], g.ankle[1] + 2, 5, c]); };
  const drawArm = (g, c, o) => { limb(g.sp, g.elb, 10, c, o); limb(g.elb, g.hand, 9, c, o); };
  const handProp = (h, s) => {
    if (prop === 'db') { ops.push(['r', h[0] - 10, h[1] - 3, 20, 6, E]); ops.push(['r', h[0] - 12, h[1] - 6, 5, 12, E]); ops.push(['r', h[0] + 7, h[1] - 6, 5, 12, E]); }
    else if (prop === 'kb') { ops.push(['l', h[0], h[1], h[0], h[1] + 6, 3, E]); ops.push(['c', h[0], h[1] + 12, 8, E]); }
    else if ((prop === 'cable' || prop === 'handle') && !(front && prop === 'handle' && s)) ops.push(['r', h[0] - 5, h[1] - 5, 10, 10, E]);
  };
  const cableLine = (h, s) => {
    if (prop === 'cable') { const c = (front && s) ? [2 * B.hip[0] - cab[0], cab[1]] : cab; ops.push(['l', h[0], h[1], c[0], c[1], 2, E]); }
    if (prop === 'band') { const c = P.cab || legs[s].ankle; ops.push(['l', h[0], h[1], c[0], c[1], 2, E]); }
  };
  const torso = () => {
    limb(B.hip, B.sh, front ? 28 : 19, 'b');
    if (front) limb(B.shs[0], B.shs[1], 12, 'b');
    ops.push(['c', B.head[0], B.head[1], 11, 'b']);
  };
  if (front) {
    torso();
    [0, 1].forEach(s => drawLeg(legs[s], 'b', 1));
    [0, 1].forEach(s => { cableLine(arms[s].hand, s); drawArm(arms[s], 'b', 1); handProp(arms[s].hand, s); });
    if (prop === 'bar' || prop === 'smith') { const a = arms[1].hand, b = arms[0].hand; const y = (a[1] + b[1]) / 2;
      ops.push(['l', Math.min(a[0], b[0]) - 34, y, Math.max(a[0], b[0]) + 34, y, 4, E]);
      ops.push(['r', Math.min(a[0], b[0]) - 34, y - 13, 6, 26, E]); ops.push(['r', Math.max(a[0], b[0]) + 28, y - 13, 6, 26, E]); }
    if (prop === 'ball') ops.push(['c', (arms[0].hand[0] + arms[1].hand[0]) / 2, arms[0].hand[1] - 4, 11, E]);
  } else {
    cableLine(arms[1].hand, 1);
    drawLeg(legs[1], 'd'); drawArm(arms[1], 'd');
    if (prop === 'db' || prop === 'kb') handProp(arms[1].hand, 1);
    torso();
    drawLeg(legs[0], 'b', 1);
    cableLine(arms[0].hand, 0);
    drawArm(arms[0], 'b', 1);
    const bp = bar || arms[0].hand;
    if (prop === 'bar' || prop === 'smith') { ops.push(['c', bp[0], bp[1], 13, E]); ops.push(['c', bp[0], bp[1], 3, 'g']); }
    else if (prop === 'ball') ops.push(['c', bp[0] + 4, bp[1] - 2, 11, E]);
    else if (prop === 'plate') { ops.push(['c', bp[0], bp[1], 11, E]); ops.push(['c', bp[0], bp[1], 3, 'g']); }
    else if (prop === 'wheel') { ops.push(['c', bp[0], bp[1] + 3, 9, E]); ops.push(['c', bp[0], bp[1] + 3, 3, 'g']); }
    else handProp(arms[0].hand, 0);
  }
  scene(P.sf);
  if (P.vb) { const [vx, vy, vw, vh] = P.vb, sx = 240 / vw, sy = 220 / vh, sc = Math.min(sx, sy);
    ops.forEach(o => { const k = o[0];
      if (k === 'l') { o[1] = (o[1] - vx) * sc; o[2] = (o[2] - vy) * sc; o[3] = (o[3] - vx) * sc; o[4] = (o[4] - vy) * sc; o[5] *= sc; }
      else if (k === 'c') { o[1] = (o[1] - vx) * sc; o[2] = (o[2] - vy) * sc; o[3] *= sc; }
      else { o[1] = (o[1] - vx) * sc; o[2] = (o[2] - vy) * sc; o[3] *= sc; o[4] *= sc; } }); }
  return ops;
}
// Pattern name for an exercise: first rule whose regex matches the name wins, then the muscle fallback.
function moFind(M, name, muscle) {
  const n = name.toLowerCase();
  for (const r of M.rules) { if (new RegExp(r[0]).test(n)) return {p: r[1], o: r[2] || {}}; }
  return {p: M.muscle[muscle] || 'idle', o: {}};
}
function moPattern(M, name, muscle, equip) {
  const f = moFind(M, name, muscle), P = Object.assign({}, M.patterns[f.p] || M.patterns.idle);
  if (f.o.hold) P.hold = f.o.hold;
  if (f.o.prop) P.prop = f.o.prop;
  if (P.hold === 'auto') { const pr = P.prop || MO_EQ[equip] || 'none'; P.hold = (P.ha || {})[pr] || M.auto[pr] || 'side'; }
  P.id = f.p;
  return P;
}
// The area a pattern moves through (floor, cable towers and thin lines left out), for cropping thumbnails.
function moBox(P, equip) {
  let x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
  const add = (x, y, r) => { x0 = Math.min(x0, x - r); y0 = Math.min(y0, y - r); x1 = Math.max(x1, x + r); y1 = Math.max(y1, y + r); };
  for (let i = 0; i < 16; i++) moFrame(P, i / 16, equip).forEach(o => {
    if (o[0] === 'l') { if (o[6] === 'e' && o[5] <= 4) return; add(o[1], o[2], o[5] / 2); add(o[3], o[4], o[5] / 2); }
    else if (o[0] === 'c') add(o[1], o[2], o[3]);
    else if (!(o[5] === 'e' && o[3] > 150)) { add(o[1], o[2], 0); add(o[1] + o[3], o[2] + o[4], 0); }
  });
  return [x0, y0, x1, y1];
}
function moDraw(ctx, ops, col, scale) {
  ctx.save(); ctx.scale(scale, scale); ctx.lineCap = 'round';
  ops.forEach(o => {
    if (o[0] === 'l') { ctx.strokeStyle = col[o[6]]; ctx.lineWidth = o[5]; ctx.beginPath(); ctx.moveTo(o[1], o[2]); ctx.lineTo(o[3], o[4]); ctx.stroke(); }
    else if (o[0] === 'c') { ctx.fillStyle = col[o[4]]; ctx.beginPath(); ctx.arc(o[1], o[2], o[3], 0, 7); ctx.fill(); }
    else { ctx.fillStyle = col[o[5]]; ctx.fillRect(o[1], o[2], o[3], o[4]); }
  });
  ctx.restore();
}
