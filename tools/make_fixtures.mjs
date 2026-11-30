// Dev tool: extracts the pure calculation code from public/index.html, runs it
// over fixture states with node, and writes JSON fixtures the Kotlin parity
// tests compare against. Run from repo root:  node tools/make_fixtures.mjs
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';

const html = readFileSync('public/index.html', 'utf8');

// --- extract single-line consts and the pure function bodies ---
const consts = html.match(/^const (DAY|MON|MONF|pd|today|ym|ymLabel|shortLabels|dim|nowK|plural) = .+$/gm).join('\n');
const series = html.match(/^const SERIES=.+$/gm).join('\n');
const slice = (from, to) => {
  const a = html.indexOf(from), b = html.indexOf(to, a);
  if (a < 0 || b < 0) throw new Error('slice not found: ' + from);
  return html.slice(a, b);
};
const calcBlock = slice('/* ---------- calculations', 'Object.assign(IC,{');
const paymentsFn = slice('function allPayments', 'function stripHTML');
const summaryFn = slice('function summaryCalc', 'function basis(');

const code = [consts, series, calcBlock, paymentsFn, summaryFn].join('\n');

// --- fixture states ---
const defaultState = JSON.parse(html.match(/<script id="state" type="application\/json">(.+?)<\/script>/s)[1]);

const richState = {
  v: 2,
  meters: {
    power: { name: 'Электричество', unit: 'кВт·ч', price: 30.5, priceUnit: 'ct', base: 120, norm: 3200, abs: 85, nk: false, readings: [
      ['2026-01-15', 12000], ['2026-02-10', 12300], ['2026-03-05', 12750], ['2026-03-05', 12810],
      ['2026-04-20', 13200], ['2026-06-01', 13900],
    ] },
    water: { name: 'Вода (холодная)', unit: 'м³', price: 4.3, priceUnit: 'eur', base: 0, norm: 0, abs: 0, nk: true, readings: [
      ['2026-01-15', 120.5], ['2026-03-01', 128.25], ['2026-05-20', 139.1],
    ] },
  },
  oil: { tankL: 2500, heightCm: 140, nk: false, entries: [
    { d: '2026-01-10', cm: 95 }, { d: '2026-01-15', l: 800, eur: 640 }, { d: '2026-02-20', cm: 80 },
    { d: '2026-03-02', l: 1000, eur: 780 }, { d: '2026-03-02', cm: 115 }, { d: '2026-05-10', cm: 60 },
  ] },
  nk: { monthly: 210, since: '2026-02', payments: [{ d: '2026-03-05', eur: 210, note: 'Nachzahlung' }] },
  rent: { monthly: 850, since: '2026-01', payments: [{ d: '2026-01-03', eur: 850, note: 'Miete Januar' }] },
};

const emptyState = { v: 2, meters: {
  power: { name: 'Электричество', unit: 'кВт·ч', price: 28.11, priceUnit: 'ct', base: 190.11, norm: 3500, abs: 98, nk: false, readings: [] },
  water: { name: 'Вода (холодная)', unit: 'м³', price: 4.5, priceUnit: 'eur', base: 0, norm: 0, abs: 0, nk: true, readings: [] },
}, oil: { tankL: 3000, heightCm: 150, nk: false, entries: [] },
  nk: { monthly: 0, payments: [] }, rent: { monthly: 0, payments: [] } };

// --- run the extracted code against a state, capture normalized output ---
function runFor(S) {
  const fn = new Function('S', `${code}
    const out = {};
    out.nowK = nowK();
    const normMonths = ms => ms.map(o => { const r = {key:o.key,label:o.label,qty:rnd(o.qty),days:o.days,fc:!!o.fc,dim:o.dim,partial:!!o.partial};
      if (o.fc) r.fcQty = rnd(o.fcQty); if (o.cost !== undefined) r.cost = rnd(o.cost); if (o.norm !== undefined) r.norm = rnd(o.norm); return r; });
    const rnd = x => typeof x === 'number' ? Math.round(x * 1e6) / 1e6 : x;
    const mc = M => { const c = meterCalc(M); const r = { r: c.r, ppu: rnd(c.ppu), months: normMonths(c.months) };
      for (const k of ['days','used','daily','year','lastRate','costTotal','yearCost','paid']) if (c[k] !== undefined) r[k] = rnd(c[k]); return r; };
    out.power = mc(S.meters.power); out.water = mc(S.meters.water);
    const oc = oilCalc(); const or = { e: oc.e, ppl: oc.ppl == null ? null : rnd(oc.ppl) };
    if (oc.nowL != null) { or.nowL = rnd(oc.nowL); or.nowD = oc.nowD; }
    for (const k of ['used','days','daily','recent','daysLeft']) if (oc[k] != null) or[k] = rnd(oc[k]);
    or.months = normMonths(oc.months); out.oil = or;
    out.rent = allPayments('rent'); out.nk = allPayments('nk');
    const sc = summaryCalc(); const sm = o => ({ key:o.key, label:o.label, power: o.power==null?null:rnd(o.power), water: o.water==null?null:rnd(o.water),
      oil: o.oil==null?null:rnd(o.oil), rent: o.rent==null?null:rnd(o.rent), nk: o.nk==null?null:rnd(o.nk), total: rnd(o.total) });
    out.summary = sc.full ? { months: sc.months.map(sm), full: sc.full.map(o=>o.key),
      avg: Object.fromEntries(Object.entries(sc.avg).map(([k,v])=>[k,rnd(v)])), span: sc.span }
      : { months: [] };
    return out;`);
  const res = fn(S);
  res.state = S;
  return res;
}

mkdirSync('mobile/shared/src/jvmTest/resources/fixtures', { recursive: true });
const cases = [['default', defaultState], ['rich', richState], ['empty', emptyState]];
for (const [name, S] of cases) {
  writeFileSync(`mobile/shared/src/jvmTest/resources/fixtures/${name}.json`, JSON.stringify(runFor(S), null, 1));
  console.log('wrote fixture:', name);
}
