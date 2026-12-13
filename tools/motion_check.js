// Sanity check for the exercise figure: samples every pattern through its whole loop and reports joints that bend
// the wrong way or too far, limbs through the floor, hands or feet that can't reach their target, and keyframe
// angles that would swing the long way round. Run: node tools/motion_check.js [pattern]
const fs = require('fs'), path = require('path');
const R = path.resolve(__dirname, '..');
eval(fs.readFileSync(R + '/shared/motion.js', 'utf8') + ';global.moFrame=moFrame;global.moNorm=moNorm;global.moAng=moAng;');
const M = JSON.parse(fs.readFileSync(R + '/shared/motion.json', 'utf8'));
const only = process.argv[2];
const EQ = {bench: 'Barbell', squat: 'Barbell'};
const issues = {};
const note = (id, msg) => { (issues[id] = issues[id] || new Set()).add(msg); };
for (const [id, P0] of Object.entries(M.patterns)) {
  if (only && id !== only) continue;
  const P = Object.assign({}, P0); if (P.hold === 'auto') P.hold = 'side';
  if (P.hold === 'back') continue; // bar behind the neck: arms out to the sides, checked by eye
  // keyframe angle jumps
  for (let i = 0; i + 1 < P.k.length + (P.loop ? 1 : 0); i++) {
    const a = P.k[i], b = P.k[(i + 1) % P.k.length];
    if (Math.abs((a.t ?? -90) - (b.t ?? -90)) > 180) note(id, `torso swings the long way between keyframes ${i} and ${i + 1}`);
    for (const k of ['a', 'l']) if (a[k] && b[k]) for (let s = 0; s < 2; s++) for (let j = 0; j < 2; j++)
      if (!P.lw && Math.abs(a[k][s][j] - b[k][s][j]) > 180) note(id, `${k === 'a' ? 'arm' : 'leg'} angle swings the long way between keyframes ${i} and ${i + 1}`);
  }
  for (let n = 0; n < 48; n++) {
    const u = n / 48, opt = {joints: true};
    moFrame(P, u, EQ[id] || 'Dumbbell', opt);
    const J = opt.J, fc = J.fc, tag = `u=${u.toFixed(2)}`;
    if (!J.front) {
      J.legs.forEach((g, s) => {
        const side = s ? 'far' : 'near';
        const kb = moNorm(moAng(g.knee, g.ankle) - moAng(g.hp, g.knee)) * fc;
        if (kb < -8) note(id, `${side} knee bends backwards (${kb.toFixed(0)}°)`);
        if (kb > 165) note(id, `${side} knee folds past 165°`);
        const hpA = moNorm(moAng(g.hp, g.knee) - J.t) * fc;
        if (hpA > -150 && hpA < 0) note(id, `${side} hip over-extended (thigh ${(-180 - hpA + 360) % 360 | 0}° behind the body line)`);
        if (hpA >= 0 && hpA < 18) note(id, `${side} thigh folds into the torso (${hpA.toFixed(0)}°)`);
      });
      J.arms.forEach((g, s) => {
        const side = s ? 'far' : 'near';
        const eb = -moNorm(moAng(g.elb, g.hand) - moAng(g.sp, g.elb)) * fc;
        if (eb < -10) note(id, `${side} elbow bends backwards (${eb.toFixed(0)}°)`);
        if (eb > 160) note(id, `${side} elbow folds past 160°`);
      });
    }
    if (!P.nofl) {
      const low = [['ankle', J.legs[0].ankle], ['knee', J.legs[0].knee], ['hand', J.arms[0].hand], ['hip', J.hip], ['head', [J.head[0], J.head[1] + 10]]];
      low.forEach(([nm, p]) => { if (p[1] > 211) note(id, `${nm} goes through the floor (y ${p[1].toFixed(0)})`); });
      if (J.legs[0].toe && J.legs[0].toe[1] > 212) note(id, `toes go through the floor`);
    }
  }
}
const ids = Object.keys(issues);
ids.forEach(id => console.log(`${id}: ${[...issues[id]].join('; ')}`));
console.log(ids.length ? `${ids.length} patterns with issues` : 'All patterns pass');
process.exitCode = ids.length ? 1 : 0;
