// Checks the JS engine against the shared fixtures and scenarios (the same ones the Kotlin tests use).
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const TC = require(path.join(root, 'web', 'engine.js'));
const rd = (p) => JSON.parse(fs.readFileSync(path.join(root, p), 'utf8'));
const dir = 'engine/src/main/resources/data/v1.1/';
const data = TC.makeData({ rulesVersion: '1.1', models: rd(dir + 'models.json').items, weapons: rd(dir + 'weapons.json').items, rules: rd(dir + 'rules.json').items });
const fixtures = rd('engine/src/test/resources/test_fixtures.json');
const scenarios = rd('engine/src/test/resources/scenarios.json');
const frac = (s) => { const [n, d] = s.split('/'); return Number(n) / Number(d || 1); };
let fail = 0, n = 0;
const near = (a, b) => Math.abs(a - b) < 1e-12;
for (const f of fixtures) {
  const ctx = scenarios[f.id];
  if (!ctx) { console.log('FAIL no scenario for', f.id); fail++; continue; }
  const r = TC.duel(data, ctx);
  const i = f.inputs;
  const want = { hitNet: i.hit_net, injDice: i.inj_dice, injMod: i.inj_mod, critBonus: i.crit_bonus === undefined ? 1 : i.crit_bonus, autoHit: !!i.auto_hit, bloodbath: !!i.bloodbath, deadly: false };
  const specOk = JSON.stringify(want) === JSON.stringify(r.resolved.spec);
  const oddsOk = near(r.odds.pHit, frac(f.pHit)) && near(r.odds.pWound, frac(f.pWound)) && near(r.odds.pDownOrWorse, frac(f.pDownOrWorse)) && near(r.odds.pOutOfAction, frac(f.pOutOfAction));
  n++;
  if (!specOk || !oddsOk) { fail++; console.log('FAIL', f.id, f.label, JSON.stringify(r.resolved.spec), r.odds); }
}
const costs = { yuzbasi: 155, 'jabirean-alchemist': 115, janissary: 137, 'lion-of-jabir': 85, 'brazen-bull': 220, 'sultanate-sapper': 63, 'azeb-skirmisher': 40, 'azeb-flamer': 56 };
for (const [id, c] of Object.entries(costs)) { n++; if (TC.totalCost(data, data.models[id]) !== c) { fail++; console.log('FAIL cost', id); } }
// Blood Marker spending: dice-count rules and exact agreement with a brute-force enumeration.
{
  const base = { hitNet: 0, injDice: 1, injMod: -1, critBonus: 1, autoHit: false, bloodbath: false };
  const eq = (a, b, m) => { n++; if (JSON.stringify(a) !== JSON.stringify(b)) { fail++; console.log('FAIL', m, JSON.stringify(a), JSON.stringify(b)); } };
  eq(TC.applyBlood(base, { targetMarkers: 2, mode: 'dice' }).spec.injDice, 3, 'dice');
  eq(TC.applyBlood(base, { targetMarkers: 6, mode: 'bloodbath' }).spec, Object.assign({}, base, { bloodbath: true }), 'bloodbath 6');
  eq(!!TC.applyBlood(base, { targetMarkers: 5, mode: 'bloodbath' }).error, true, 'bloodbath needs 6');
  eq(TC.applyBlood(base, { targetMarkers: 3, mode: 'bloodbath', targetDown: true }).spec.bloodbath, true, 'bloodbath down');
  eq(TC.applyBlood(base, { targetMarkers: 5, mode: 'bloodbath', targetDown: true }).spec.injDice, 3, 'bloodbath extras');
  eq(TC.applyBlood(base, { attackerSpent: 2 }).spec.hitNet, -2, 'hit dice');
  eq(TC.applyBlood(Object.assign({}, base, { autoHit: true }), { attackerSpent: 2 }).spec.hitNet, 0, 'auto hit ignores');
  // brute force: 5 dice keep highest 2 versus the multiset enumeration
  let bf = new Map(); const d = [1,1,1,1,1];
  for (let a=1;a<=6;a++)for(let b=1;b<=6;b++)for(let c=1;c<=6;c++)for(let e=1;e<=6;e++)for(let f=1;f<=6;f++){const s2=[a,b,c,e,f].sort((x,y)=>x-y);const v=s2[3]+s2[4];bf.set(v,(bf.get(v)||0)+1);}
  const P = TC.pool(5, 2, 'hi'); let ok = true; bf.forEach((c, v) => { if (Math.abs(P.get(v) - c / 7776) > 1e-12) ok = false; });
  eq(ok, true, 'pool enumeration matches brute force');
}
{
  const base = { attackerId: 'janissary', weaponId: data.models.janissary.weapons.find((w) => data.weapons[w].kind === 'MELEE'), defenderId: 'azeb-skirmisher' };
  const a = TC.resolve(data, base).spec.hitNet, b = TC.resolve(data, Object.assign({ divingCharge: true }, base)).spec.hitNet;
  n++; if (b !== a + 1) { fail++; console.log('FAIL diving charge', a, b); }
}
console.log(n + ' checks, ' + fail + ' failed');
process.exit(fail ? 1 : 0);
