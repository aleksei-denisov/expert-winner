// Checks the web app's heating migration (public/index.html: migrateHeating, syncHeating)
// against the rules of Android's HeatingMigration.kt. Run from repo root:
//   node tools/test_web_migration.mjs
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';

const html = readFileSync('public/index.html', 'utf8');
const grab = (name) => {
  const a = html.indexOf(`function ${name}(`);
  if (a < 0) throw new Error('not found: ' + name);
  let depth = 0, i = html.indexOf('{', a);
  for (; i < html.length; i++) {
    if (html[i] === '{') depth++;
    else if (html[i] === '}' && --depth === 0) break;
  }
  return html.slice(a, i + 1);
};
const HEATING_V3_FLAG = /const HEATING_V3 = (true|false);/.exec(html)[1] === 'true';
const { migrateHeating, syncHeating, derivedModules, migrateProfile } = new Function(
  `const HEATING_V3 = ${HEATING_V3_FLAG};\n${grab('migrateHeating')}\n${grab('syncHeating')}\n${grab('derivedModules')}\n${grab('migrateProfile')}\nreturn { migrateHeating, syncHeating, derivedModules, migrateProfile };`,
)();
const v2 = (oil) => ({ v: 2, meters: {}, oil: { tankL: 3000, heightCm: 150, nk: false, entries: [], ...oil }, nk: {}, rent: {} });
const copy = (x) => JSON.parse(JSON.stringify(x));
let n = 0;
const test = (name, fn) => { fn(); n++; console.log('ok  ', name); };

test('flag off: v2 stays v2, nothing added', () => {
  const S = v2({ entries: [{ d: '2026-01-10', cm: 95 }] });
  migrateHeating(S, false);
  assert.equal(S.v, 2);
  assert.equal(S.heating, undefined);
});

test('v2 with oil entries -> one oil source with the same entries (Android vector)', () => {
  const entries = [{ d: '2026-01-10', cm: 95 }, { d: '2026-01-15', l: 800, eur: 640 }];
  const S = v2({ entries, tankL: 2500, heightCm: 140 });
  migrateHeating(S, true);
  assert.equal(S.v, 4);
  assert.equal(S.heating.sources.length, 1);
  const src = S.heating.sources[0];
  assert.deepEqual([src.id, src.type, src.engine, src.name], ['oil', 'oil', 'tank', 'Масло']);
  assert.deepEqual(src.entries, entries);
  assert.equal(src.tankL, 2500);
  assert.equal(src.heightCm, 140);
  assert.deepEqual(S.oil.entries, entries, 'oil mirror is kept');
});

test('v2 with default empty oil -> sources stay empty (onboarding)', () => {
  const S = v2({});
  migrateHeating(S, true);
  assert.equal(S.v, 4);
  assert.deepEqual(S.heating.sources, []);
});

test('oil nk alone counts as data', () => {
  const S = v2({ nk: true });
  migrateHeating(S, true);
  assert.equal(S.heating.sources.length, 1);
  assert.equal(S.heating.sources[0].nk, true);
});

test('idempotent: running twice does not duplicate the oil source', () => {
  const S = v2({ entries: [{ d: '2026-01-10', cm: 95 }] });
  migrateHeating(S, true);
  const once = copy(S);
  migrateHeating(S, true);
  assert.deepEqual(S, once);
});

test('v3 written by Android: the source tank data wins over a stale oil field', () => {
  const S = { v: 3, oil: { tankL: 3000, heightCm: 150, nk: false, entries: [] },
    heating: { sources: [{ id: 'oil', type: 'oil', engine: 'tank', tankL: 2500, heightCm: 140, nk: true,
      entries: [{ d: '2026-02-01', cm: 80 }] }] } };
  migrateHeating(S, true);
  assert.equal(S.oil.tankL, 2500);
  assert.equal(S.oil.nk, true);
  assert.deepEqual(S.oil.entries, [{ d: '2026-02-01', cm: 80 }]);
  assert.equal(S.heating.sources.length, 1);
});

test('keeps sources of other types (gas written by a newer app)', () => {
  const S = { v: 3, oil: {}, heating: { sources: [{ id: 'gas1', type: 'gas', engine: 'meter', readings: [] }] } };
  migrateHeating(S, true);
  assert.deepEqual(S.heating.sources.map(x => x.id), ['gas1'], 'no oil source added: oil has no data');
});

test('syncHeating copies edits of the oil screen into the oil source before a save', () => {
  const S = v2({ entries: [{ d: '2026-01-10', cm: 95 }] });
  migrateHeating(S, true);
  S.oil.entries.push({ d: '2026-02-10', cm: 70 });
  S.oil.tankL = 2400;
  const before = copy(S.heating);
  syncHeating(S);
  if (HEATING_V3_FLAG) {
    assert.equal(S.heating.sources[0].entries.length, 2);
    assert.equal(S.heating.sources[0].tankL, 2400);
  } else {
    assert.deepEqual(S.heating, before, 'with the flag off sync changes nothing');
  }
});

// ---- profile / modules / contracts / mortgage (same vectors as ProfileModulesTest.kt) ----
const full = (over) => ({ v: 3, meters: { power: { readings: [], price: 0 }, water: { readings: [], price: 0 } },
  oil: { entries: [] }, nk: { payments: [] }, rent: { payments: [] }, ...over });
const existing = () => full({ meters: { power: { readings: [['2026-10-01', 100]], price: 0 }, water: { readings: [], price: 0 } },
  rent: { monthly: 1200, payments: [{ d: '2026-11-01', eur: 1200 }] } });

test('profile: flag off adds nothing', () => {
  const S = existing();
  migrateProfile(S, false);
  assert.equal(S.profile, undefined);
  assert.equal(S.modules, undefined);
  assert.equal(S.contracts, undefined);
});

test('profile: new account has no modules chosen yet and housing is empty', () => {
  const S = full({});
  migrateProfile(S, true);
  assert.equal(S.modules, undefined);
  assert.equal(S.profile.housing, '');
  assert.deepEqual(S.contracts, []);
});

test('profile: existing account keeps its screens (modules derived from data, housing rent)', () => {
  const S = existing();
  migrateProfile(S, true);
  assert.deepEqual(S.modules, ['power', 'rent']);
  assert.equal(S.profile.housing, 'rent');
});

test('profile: chosen modules and housing are kept', () => {
  const S = existing();
  S.modules = ['heating']; S.profile = { housing: 'own', showHouse: false };
  migrateProfile(S, true);
  assert.deepEqual(S.modules, ['heating']);
  assert.equal(S.profile.housing, 'own');
});

test('profile: idempotent, and contracts/mortgage written by another client are kept', () => {
  const S = existing();
  S.contracts = [{ id: 'c1', target: 'power', end: '2027-03-31' }];
  S.mortgage = { lender: 'Bank', balance: 250000 };
  migrateProfile(S, true);
  const once = copy(S);
  migrateProfile(S, true);
  assert.deepEqual(S, once);
  assert.equal(S.contracts.length, 1);
  assert.equal(S.mortgage.lender, 'Bank');
});

test('derivedModules: heating counts for oil data, an oil nk flag or any heating source', () => {
  assert.deepEqual(derivedModules(full({ oil: { entries: [{ d: '2026-01-10', cm: 95 }] } })), ['heating']);
  assert.deepEqual(derivedModules(full({ oil: { entries: [], nk: true } })), ['heating']);
  assert.deepEqual(derivedModules(full({ heating: { sources: [{ id: 'gas1' }] } })), ['heating']);
  assert.equal(derivedModules(full({})), null);
});

console.log(`\n${n} web migration checks passed (HEATING_V3 is ${HEATING_V3_FLAG})`);
