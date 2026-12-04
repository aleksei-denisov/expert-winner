// Checks the web app's offline merge (public/index.html: mergeState) with the same cases as
// mobile/shared/src/jvmTest/.../StateMergeTest.kt. Run from repo root:
//   node tools/test_web_merge.mjs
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
const { mergeState, stateSame } = new Function(`${grab('stateSame')}\n${grab('mergeState')}\nreturn { mergeState, stateSame };`)();
const j = JSON.parse;
const merge = (base, server, pending) => mergeState(base === null ? null : j(base), j(server), j(pending));
let n = 0;
const test = (name, fn) => { fn(); n++; console.log('ok  ', name); };

test('offline reading is added to the server readings', () => {
  const base = '{"meters":{"power":{"readings":[["2026-10-01",100]]}}}';
  const server = '{"meters":{"power":{"readings":[["2026-10-01",100],["2026-10-15",150]]}}}';
  const pending = '{"meters":{"power":{"readings":[["2026-10-01",100],["2026-10-20",170]]}}}';
  assert.deepEqual(merge(base, server, pending),
    j('{"meters":{"power":{"readings":[["2026-10-01",100],["2026-10-15",150],["2026-10-20",170]]}}}'));
});
test('offline change wins where the server did not change', () => {
  const base = '{"a":{"price":30,"base":5},"oil":{"tankL":3000}}';
  const server = '{"a":{"price":30,"base":5},"oil":{"tankL":3500}}';
  const pending = '{"a":{"price":32,"base":5},"oil":{"tankL":3000}}';
  assert.deepEqual(merge(base, server, pending), j('{"a":{"price":32,"base":5},"oil":{"tankL":3500}}'));
});
test('conflicting scalar keeps the server value', () => {
  assert.deepEqual(merge('{"price":30}', '{"price":31}', '{"price":32}'), j('{"price":31}'));
});
test('entry deleted offline is removed', () => {
  const base = '{"oil":{"entries":[{"d":"2026-01-01","l":500},{"d":"2026-02-01","l":600}]}}';
  const server = '{"oil":{"entries":[{"d":"2026-01-01","l":500},{"d":"2026-02-01","l":600},{"d":"2026-03-01","l":700}]}}';
  const pending = '{"oil":{"entries":[{"d":"2026-02-01","l":600}]}}';
  assert.deepEqual(merge(base, server, pending),
    j('{"oil":{"entries":[{"d":"2026-02-01","l":600},{"d":"2026-03-01","l":700}]}}'));
});
test('edited entry is replaced, not duplicated', () => {
  const base = '{"p":[{"d":"2026-01-01","eur":100}]}';
  const server = '{"p":[{"d":"2026-01-01","eur":100},{"d":"2026-01-05","eur":50}]}';
  const pending = '{"p":[{"d":"2026-01-01","eur":110}]}';
  assert.deepEqual(merge(base, server, pending),
    j('{"p":[{"d":"2026-01-01","eur":110},{"d":"2026-01-05","eur":50}]}'));
});
test('without a base lists are united', () => {
  const server = '{"p":[{"d":"2026-01-01","eur":100}]}';
  const pending = '{"p":[{"d":"2026-01-01","eur":100},{"d":"2026-01-09","eur":20}]}';
  assert.deepEqual(merge(null, server, pending),
    j('{"p":[{"d":"2026-01-01","eur":100},{"d":"2026-01-09","eur":20}]}'));
});
test('unchanged offline returns the server state', () => {
  const s = '{"x":[1,2]}';
  assert.deepEqual(merge(s, '{"x":[1,2,3]}', s), j('{"x":[1,2,3]}'));
});
test('key order does not matter when comparing', () => {
  assert.ok(stateSame({ a: 1, b: { c: 2, d: 3 } }, { b: { d: 3, c: 2 }, a: 1 }));
});
test('source edited on both sides is merged, not duplicated', () => {
  assert.deepEqual(merge('{"heating":{"sources":[{"id":"gas","price":1,"readings":[["2026-01-01",1]]}]}}',
    '{"heating":{"sources":[{"id":"gas","price":2,"readings":[["2026-01-01",1],["2026-02-01",2]]}]}}',
    '{"heating":{"sources":[{"id":"gas","price":1,"readings":[["2026-01-01",1],["2026-03-01",3]]}]}}'),
    j('{"heating":{"sources":[{"id":"gas","price":2,"readings":[["2026-01-01",1],["2026-02-01",2],["2026-03-01",3]]}]}}'));
});
test('removed record stays removed, a changed one survives', () => {
  assert.deepEqual(merge('{"events":[{"id":"a","label":"x"},{"id":"b","label":"y"}]}',
    '{"events":[{"id":"a","label":"x"},{"id":"b","label":"z"}]}',
    '{"events":[]}'),
    j('{"events":[{"id":"b","label":"z"}]}'));
});
test('one tariff entry per date', () => {
  assert.deepEqual(merge('{"tariffs":[{"d":"2026-01-01","price":30}]}',
    '{"tariffs":[{"d":"2026-01-01","price":30},{"d":"2026-05-01","price":40}]}',
    '{"tariffs":[{"d":"2026-01-01","price":30},{"d":"2026-05-01","price":41}]}'),
    j('{"tariffs":[{"d":"2026-01-01","price":30},{"d":"2026-05-01","price":40}]}'));
});
console.log(`${n} tests passed`);
