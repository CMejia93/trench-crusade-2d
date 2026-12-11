/* Trench Crusade odds engine (JavaScript port of the Kotlin :engine module, rules v1.1).
   Pure functions, no DOM. Verified against the same fixtures and scenarios as the Kotlin tests. */
(function (root, factory) {
  if (typeof module === 'object' && module.exports) module.exports = factory();
  else root.TC = factory();
})(typeof self !== 'undefined' ? self : this, function () {
  'use strict';

  // ---- dice ----
  const poolCache = new Map();
  function keepSum(dice, keep, mode) {
    if (mode === 'all' || keep >= dice.length) return dice.reduce((a, b) => a + b, 0);
    const s = dice.slice().sort((a, b) => a - b);
    const part = mode === 'hi' ? s.slice(s.length - keep) : s.slice(0, keep);
    return part.reduce((a, b) => a + b, 0);
  }
  /** Distribution of the sum of `count` d6 keeping `keep` highest/lowest (or all). Map(sum -> probability). */
  function pool(count, keep, mode) {
    const key = count + ':' + keep + ':' + mode;
    if (poolCache.has(key)) return poolCache.get(key);
    // Enumerate multisets of faces weighted by the multinomial coefficient (same counts as all 6^n ordered rolls).
    const fact = [1]; for (let k = 1; k <= count; k++) fact.push(fact[k - 1] * k);
    const counts = new Map();
    const c = [0, 0, 0, 0, 0, 0, 0];
    const kept = () => {
      let left = (mode === 'all' || keep >= count) ? count : keep, total = 0;
      if (mode === 'all' || keep >= count) { for (let f = 1; f <= 6; f++) total += f * c[f]; return total; }
      if (mode === 'hi') { for (let f = 6; f >= 1 && left > 0; f--) { const t = Math.min(left, c[f]); total += t * f; left -= t; } }
      else { for (let f = 1; f <= 6 && left > 0; f++) { const t = Math.min(left, c[f]); total += t * f; left -= t; } }
      return total;
    };
    const rec = (face, remaining) => {
      if (face === 6) {
        c[6] = remaining;
        let ways = fact[count]; for (let f = 1; f <= 6; f++) ways /= fact[c[f]];
        const v = kept(); counts.set(v, (counts.get(v) || 0) + Math.round(ways));
        return;
      }
      for (let k = 0; k <= remaining; k++) { c[face] = k; rec(face + 1, remaining - k); }
    };
    rec(1, count);
    const total = Math.pow(6, count);
    const out = new Map();
    counts.forEach((c, v) => out.set(v, c / total));
    poolCache.set(key, out);
    return out;
  }
  const modeFor = (net) => (net > 0 ? 'hi' : net < 0 ? 'lo' : 'all');
  const probWhere = (dist, pred) => { let p = 0; dist.forEach((q, v) => { if (pred(v)) p += q; }); return p; };

  /** Success roll: net N dice -> {fail, success, crit}. */
  function successProbs(net) {
    const d = pool(2 + Math.abs(net), 2, modeFor(net));
    return { fail: probWhere(d, (v) => v <= 6), success: probWhere(d, (v) => v >= 7 && v <= 11), crit: probWhere(d, (v) => v >= 12) };
  }
  function passChance(net) { const p = successProbs(net); return p.success + p.crit; }

  /** Injury roll total (with modifier) distribution. */
  function injuryDist(injDice, mod, bloodbath, deadly) {
    const base = (bloodbath || deadly) ? 3 : 2;
    const raw = pool(base + Math.abs(injDice), base, modeFor(injDice));
    const out = new Map();
    raw.forEach((p, v) => out.set(v + mod, p));
    return out;
  }

  /** Exact per-attack odds. spec = {hitNet, injDice, injMod, critBonus, autoHit, bloodbath}. */
  function attackExact(s) {
    let plain, crit;
    if (s.autoHit) { plain = 1; crit = 0; } else { const p = successProbs(s.hitNet); plain = p.success; crit = p.crit; }
    let wound = 0, down = 0, oa = 0;
    [[plain, 0], [crit, s.critBonus]].forEach(([p, extra]) => {
      if (p === 0) return;
      const d = injuryDist(s.injDice + extra, s.injMod, s.bloodbath, s.deadly);
      wound += p * (1 - probWhere(d, (v) => v <= 1));
      down += p * probWhere(d, (v) => v >= 7);
      oa += p * probWhere(d, (v) => v >= 9);
    });
    return { pHit: plain + crit, pWound: wound, pDownOrWorse: down, pOutOfAction: oa };
  }

  // ---- data ----
  function makeData(raw) {
    const by = (arr) => Object.fromEntries(arr.map((x) => [x.id, x]));
    // JSON omits empty lists (Kotlin defaults); fill them in so the rest of the code can rely on arrays.
    raw.models.forEach((m) => { ['weapons', 'gear', 'abilities', 'keywords', 'unmodeled'].forEach((k) => { m[k] = m[k] || []; }); m.ammoOn = m.ammoOn || {}; m.armour = m.armour || 0; });
    raw.weapons.forEach((w) => { w.tags = w.tags || []; w.effects = w.effects || []; w.cost = w.cost || 0; });
    raw.rules.forEach((r) => { r.tags = r.tags || []; r.effects = r.effects || []; r.cost = r.cost || 0; });
    return { rulesVersion: raw.rulesVersion, models: by(raw.models), weapons: by(raw.weapons), rules: by(raw.rules) };
  }
  function totalCost(data, m) {
    return m.baseCost + [...m.weapons.map((w) => data.weapons[w]), ...m.gear.map((r) => data.rules[r]), ...(m.abilities || []).map((r) => data.rules[r])]
      .reduce((a, x) => a + (x.cost || 0), 0);
  }

  // ---- resolver ----
  const ARMOUR_CAP = 3;
  function resolve(data, ctx) {
    const attacker = data.models[ctx.attackerId], defender = data.models[ctx.defenderId], weapon = data.weapons[ctx.weaponId];
    if (!attacker || !defender || !weapon) throw new Error('unknown id in context');
    const enforce = ctx.enforceLoadout !== false;
    if (enforce && attacker.weapons.indexOf(ctx.weaponId) < 0) throw new Error(attacker.name + ' does not carry ' + weapon.name);
    const ranged = weapon.kind === 'RANGED';
    const range = ctx.range || 'SHORT';
    const log = [];

    const gearOf = (m) => (m.gear || []).map((r) => data.rules[r]);
    const abilOf = (m) => (m.abilities || []).map((r) => data.rules[r]);
    function sources(owner, scopes, weapons, used) {
      const list = [];
      weapons.forEach((w) => list.push([w.name, w.effects || []]));
      gearOf(owner)
        .filter((r) => (r.tags || []).indexOf('AMMUNITION') < 0 || (used && (owner.ammoOn || {})[r.id] === used.id))
        .forEach((r) => list.push([r.name, r.effects || []]));
      abilOf(owner).forEach((r) => list.push([r.name, r.effects || []]));
      const out = [];
      list.forEach(([label, es]) => es.forEach((e) => { if (scopes.indexOf(e.scope || 'ATTACKING') >= 0) out.push({ label, e }); }));
      return out;
    }
    const atkSrc = sources(attacker, ['ATTACKING', 'ALWAYS'], [weapon], weapon);
    const defSrc = sources(defender, ['DEFENDING', 'ALWAYS'], defender.weapons.map((w) => data.weapons[w]), null);
    const targetTough = defSrc.some((s) => s.e.stat === 'TOUGH');

    const holds = (c) => ({
      RANGED: ranged, MELEE: !ranged,
      LONG_RANGE: ranged && range === 'LONG', SHORT_RANGE: ranged && range === 'SHORT',
      TARGET_IN_COVER: !!ctx.targetInCover, TARGET_DOWN: !!ctx.targetDown, ATTACKER_DOWN: !!ctx.attackerDown,
      CHARGED: !!ctx.attackerCharged, TARGET_TOUGH: targetTough, TARGET_NOT_ACTIVATED: !ctx.targetActivated,
      TARGET_LIVING: !(defender.keywords || []).some((k) => k === 'DEMONIC' || k === 'BLACK GRAIL'),
      LIGHT_WEAPON: (weapon.tags || []).indexOf('HEAVY') < 0 && (weapon.tags || []).indexOf('GRENADE') < 0,
    })[c];
    const active = atkSrc.concat(defSrc).filter((s) => (s.e.when || []).every(holds));
    const amt = (e) => (e.amount === undefined ? 1 : e.amount);
    const sum = (stat) => active.filter((s) => s.e.stat === stat).reduce((a, s) => a + amt(s.e), 0);
    const has = (stat) => active.some((s) => s.e.stat === stat);
    const note = (stat) => active.filter((s) => s.e.stat === stat).forEach((s) => log.push((amt(s.e) >= 0 ? '+' : '') + amt(s.e) + ' ' + stat + ' (' + s.label + ')'));
    const signed = (n) => (n >= 0 ? '+' + n : '' + n);

    let hit = ranged ? attacker.ranged : attacker.melee;
    if (hit === null || hit === undefined) throw new Error(attacker.name + ' has no ' + (ranged ? 'Ranged' : 'Melee') + ' stat');
    log.push(signed(hit) + ' ' + (ranged ? 'Ranged' : 'Melee') + ' stat (' + attacker.name + ')');
    note('HIT_DICE'); hit += sum('HIT_DICE');

    const shotgun = has('SHOTGUN');
    const inv = has('UNNATURAL_INVERSION'), rc = inv ? 1 : -1, invNote = inv ? ', Unnatural Inversion' : '';
    if (ranged && range === 'LONG' && !has('IGNORE_LONG_RANGE') && !shotgun) { hit += rc; log.push(signed(rc) + ' HIT_DICE (long range' + invNote + ')'); }
    if (ranged && ctx.targetInCover && !has('IGNORE_COVER')) { hit += rc; log.push(signed(rc) + ' HIT_DICE (target in cover' + invNote + ')'); }
    if (!ranged && ctx.divingCharge) { hit += 1; log.push('+1 HIT_DICE (Diving Charge)'); }
    if (ctx.attackerDown) { hit -= 1; log.push('-1 HIT_DICE (attacker Down)'); }
    const atkFear = atkSrc.some((s) => s.e.stat === 'FEAR'), atkNeg = atkSrc.some((s) => s.e.stat === 'NEGATE_FEAR');
    const defFear = defSrc.some((s) => s.e.stat === 'FEAR');
    if (!ranged && defFear && !atkFear && !atkNeg) { hit -= 1; log.push('-1 HIT_DICE (target FEAR)'); }
    else if (!ranged && defFear) log.push('target FEAR cancelled');
    if (has('AUTO_HIT')) { hit = 0; log.push('to-hit dice ignored (auto hit)'); }

    let injDice = sum('INJ_DICE'); note('INJ_DICE');
    if (ranged && range === 'LONG' && shotgun) { injDice -= 1; log.push('-1 INJ_DICE (SHOTGUN at long range)'); }
    if (!ranged && ctx.targetDown) { injDice += 1; log.push('+1 INJ_DICE (melee vs Down target)'); }

    let armour = (defender.armour || 0) + sum('ARMOUR');
    if (armour > 0) log.push('armour ' + armour + ' (' + defender.name + ')');
    if (has('IGNORE_ARMOUR')) { armour = 0; log.push('IGNORE ARMOUR: armour 0'); }
    else if (has('ARMOUR_PIERCING')) { armour = Math.max(0, armour - 1); log.push('ARMOUR PIERCING: armour ' + armour); }
    const impervious = sum('IMPERVIOUS_ARMOUR');
    if (impervious > 0) { armour += impervious; log.push('IMPERVIOUS armour ' + impervious + ' (not reduced)'); }
    note('INJ_MOD');
    const rawMod = sum('INJ_MOD') - armour;
    const injMod = Math.max(rawMod, -ARMOUR_CAP);
    if (injMod !== rawMod) log.push('injury modifier capped at -' + ARMOUR_CAP + ' (was ' + rawMod + ')');
    note('CRIT_BONUS');
    const critBonus = 1 + sum('CRIT_BONUS');
    const autoHit = has('AUTO_HIT');
    if (autoHit) log.push('AUTO HIT (no roll, cannot crit)');
    return { spec: { hitNet: hit, injDice, injMod, critBonus, autoHit, bloodbath: !!ctx.bloodbath, deadly: has('DEADLY') }, breakdown: log, targetHasTough: targetTough };
  }
  /**
   * Blood Marker spending on top of a resolved attack.
   * blood = { targetMarkers 0-6, mode 'none'|'dice'|'bloodbath', targetDown, attackerSpent 0-6 }.
   * 'dice' spends every target marker for +1 INJURY DICE each. 'bloodbath' spends 6 (3 if the target is Down) and the
   * rest as extra dice. attackerSpent is the number of the attacker's own markers the defender spends for -1 DICE each.
   */
  function applyBlood(spec, blood) {
    const b = blood || {};
    const out = Object.assign({}, spec), notes = [];
    const spentOnHit = Math.max(0, Math.min(6, b.attackerSpent | 0));
    if (spentOnHit && !spec.autoHit) { out.hitNet -= spentOnHit; notes.push('-' + spentOnHit + ' to-hit dice (defender spends ' + spentOnHit + ' of the attacker\'s Blood Markers)'); }
    const have = Math.max(0, Math.min(6, b.targetMarkers | 0));
    const need = b.targetDown ? 3 : 6;
    if (b.mode === 'dice' && have > 0) { out.injDice += have; notes.push('+' + have + ' injury dice (spending ' + have + ' of the target\'s Blood Markers)'); }
    else if (b.mode === 'bloodbath') {
      if (have < need) return { spec: out, notes, error: 'Bloodbath needs ' + need + ' Blood Markers on the target' + (b.targetDown ? ' (it is Down)' : '') + '.' };
      out.bloodbath = true; out.injDice += have - need;
      notes.push('Bloodbath Roll: 3 dice, spending ' + need + ' markers' + (have > need ? ', +' + (have - need) + ' injury dice from the rest' : ''));
    }
    return { spec: out, notes };
  }
  function duel(data, ctx, blood) {
    const r = resolve(data, ctx);
    if (!blood) return { resolved: r, odds: attackExact(r.spec) };
    const b = applyBlood(r.spec, blood);
    if (b.error) throw new Error(b.error);
    return { resolved: Object.assign({}, r, { spec: b.spec, breakdown: r.breakdown.concat(b.notes) }), odds: attackExact(b.spec) };
  }

  return { pool, successProbs, passChance, injuryDist, attackExact, makeData, totalCost, resolve, duel, applyBlood };
});
