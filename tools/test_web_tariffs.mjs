// Checks the web app's dated tariffs (public/index.html) with the same numbers as
// mobile/shared/src/jvmTest/.../TariffHistoryTest.kt. Run from repo root:
//   node tools/test_web_tariffs.mjs
import { readFileSync } from 'node:fs';
import assert from 'node:assert/strict';

const html = readFileSync('public/index.html', 'utf8');
const consts = html.match(/^const (DAY|MON|pd|today|ym|ymLabel|dim) = .+$/gm).join('\n');
const a = html.indexOf('/* ---------- calculations'), b = html.indexOf('Object.assign(IC,{', a);
const { meterCalc, applyTariff, removeDated } = new Function(
  `${consts}\n${html.slice(a, b)}\nreturn { meterCalc, applyTariff, removeDated };`)();
const meter = () => ({ price: 30, priceUnit: 'ct', base: 0, norm: 0, abs: 50,
  readings: [['2026-01-01', 0], ['2026-03-02', 600]] }); // 60 days, 10 per day
const near = (x, y) => assert.ok(Math.abs(x - y) < 1e-6, `${x} != ${y}`);
let n = 0;
const test = (name, fn) => { fn(); n++; console.log('ok  ', name); };

test('a new tariff does not change the past', () => {
  const M = meter();
  applyTariff(M, { price: 40, base: 0, abs: 70 }, '2026-02-01', false);
  assert.deepEqual(M.tariffs, [{ d: '2000-01-01', price: 30, base: 0 }, { d: '2026-02-01', price: 40, base: 0 }]);
  const c = meterCalc(M);
  near(c.months[0].cost, 310 * 0.3);
  near(c.months[1].cost, 280 * 0.4);
  near(c.costTotal, 310 * 0.3 + 290 * 0.4);
  near(c.paid, (31 * 50 + 29 * 70) / 30.4375);
  assert.deepEqual([c.price, c.abs, M.price, M.abs], [40, 70, 40, 70]);
});
test('a correction replaces the values and recalculates the past', () => {
  const M = meter();
  applyTariff(M, { price: 35, base: 0, abs: 50 }, '2026-02-01', true);
  assert.equal(M.tariffs, undefined);
  assert.equal(M.abschlags, undefined);
  near(meterCalc(M).costTotal, 600 * 0.35);
});
test('the first tariff of a meter starts no history', () => {
  const M = { ...meter(), price: 0, abs: 0 };
  applyTariff(M, { price: 30, base: 120, abs: 50 }, '2026-02-01', false);
  assert.equal(M.tariffs, undefined);
  assert.deepEqual([M.price, M.base, M.abs], [30, 120, 50]);
});
test('a future tariff does not become the current one', () => {
  const M = meter();
  applyTariff(M, { price: 99, base: 0 }, '2999-01-01', false);
  assert.equal(M.price, 30);
  assert.equal(meterCalc(M).price, 30);
});
test('removing an entry restores the earlier price', () => {
  const M = meter();
  applyTariff(M, { price: 40, base: 0 }, '2026-02-01', false);
  removeDated(M, 'tariffs', '2026-02-01');
  assert.equal(M.price, 30);
  near(meterCalc(M).costTotal, 600 * 0.3);
});
console.log(`${n} tests passed`);
