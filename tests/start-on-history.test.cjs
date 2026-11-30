const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

// Runs start-on-history.js against a tiny fake DOM: radio groups with the given option counts.
function setup(href, groups) {
  const loc = new URL(href);
  const clicks = [];
  const replaced = [];
  const mk = (n) => ({
    querySelectorAll: () => Array.from({length: n}, (_, i) => ({
      i, checked: i === 0,
      getAttribute(k) { return k === 'aria-checked' ? String(this.checked) : null; },
      click() { clicks.push(i); this.checked = true; },
    })),
  });
  const rendered = groups.map(mk);
  // the radio objects are created per call; keep one set per group so clicks are consistent
  const sets = rendered.map((g) => g.querySelectorAll());
  const doc = {querySelectorAll: () => rendered.map((g, k) => ({querySelectorAll: () => sets[k]}))};
  let tick;
  const ctx = {
    window: {}, document: doc, URLSearchParams,
    location: {pathname: loc.pathname, search: loc.search, hash: loc.hash},
    history: {state: null, replaceState: (_s, _t, url) => replaced.push(url)},
    setInterval: (fn) => { tick = fn; return 1; }, clearInterval: () => { tick = null; },
  };
  vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../app/src/main/assets/start-on-history.js'), 'utf8'), ctx);
  return {clicks, replaced, run: () => { while (tick) tick(); }, hasTimer: () => !!tick};
}

test('clicks the second option of the two-option group and removes the marker', () => {
  const t = setup('http://h:8899/sessions?hr=history', [2]);
  t.run();
  assert.deepEqual(t.clicks, [1]);
  assert.deepEqual(t.replaced, ['/sessions']);
});

test('ignores groups that do not have exactly two options', () => {
  const t = setup('http://h:8899/sessions?hr=history', [3, 2]);
  t.run();
  assert.deepEqual(t.clicks, [1]);
});

test('does nothing without the marker', () => {
  const t = setup('http://h:8899/sessions', [2]);
  assert.equal(t.hasTimer(), false);
  assert.deepEqual(t.clicks, []);
});

test('does nothing on other pages', () => {
  const t = setup('http://h:8899/chat?hr=history', [2]);
  assert.equal(t.hasTimer(), false);
});

test('gives up after about ten seconds and still removes the marker', () => {
  const t = setup('http://h:8899/sessions?hr=history&profile=work', [3]);
  t.run();
  assert.deepEqual(t.clicks, []);
  assert.deepEqual(t.replaced, ['/sessions?profile=work']);
});
