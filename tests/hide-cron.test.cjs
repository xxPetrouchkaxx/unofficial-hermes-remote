const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

// Runs hide-cron-sessions.js against a fake window whose fetch records what it was asked for.
function setup() {
  const calls = [];
  const win = {
    fetch(input, init) { calls.push({input, init}); return Promise.resolve({ok: true}); },
  };
  const location = new URL('http://example.test:8899/chat');
  const ctx = {window: win, location, URL, Request: class { constructor(u, o) { this.url = u; this.method = (o && o.method) || 'GET'; } }};
  vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../app/src/main/assets/hide-cron-sessions.js'), 'utf8'), ctx);
  return {win, calls};
}

const asked = (c) => new URL(c.input, 'http://example.test:8899/').searchParams;

test('recent-session list asks the server to leave cron runs out', async () => {
  const {win, calls} = setup();
  await win.fetch('http://example.test:8899/api/sessions?limit=20&offset=0&order=recent');
  assert.equal(asked(calls[0]).get('exclude_sources'), 'cron');
  assert.equal(asked(calls[0]).get('order'), 'recent');
  assert.equal(asked(calls[0]).get('limit'), '20');
});

test('keeps the profile parameter and relative URLs', async () => {
  const {win, calls} = setup();
  await win.fetch('/api/sessions?limit=20&offset=0&order=recent&profile=work');
  assert.equal(asked(calls[0]).get('exclude_sources'), 'cron');
  assert.equal(asked(calls[0]).get('profile'), 'work');
});

test('leaves the Sessions page list (order=created) alone', async () => {
  const {win, calls} = setup();
  const url = 'http://example.test:8899/api/sessions?limit=20&offset=0&order=created';
  await win.fetch(url);
  assert.equal(calls[0].input, url);
});

test('does not override an explicit source filter', async () => {
  const {win, calls} = setup();
  for (const extra of ['source=cron', 'sources=cron,cli', 'exclude_sources=tui']) {
    const url = `http://example.test:8899/api/sessions?order=recent&${extra}`;
    await win.fetch(url);
    assert.equal(calls.pop().input, url);
  }
});

test('ignores other endpoints, other origins and non-GET requests', async () => {
  const {win, calls} = setup();
  for (const url of ['http://example.test:8899/api/sessions/abc/messages?order=recent', 'http://other.test/api/sessions?order=recent']) {
    await win.fetch(url);
    assert.equal(calls.pop().input, url);
  }
  const post = 'http://example.test:8899/api/sessions?order=recent';
  await win.fetch(post, {method: 'POST'});
  assert.equal(calls.pop().input, post);
});

test('injecting twice wraps fetch only once', async () => {
  const {win, calls} = setup();
  const code = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/hide-cron-sessions.js'), 'utf8');
  vm.runInNewContext(code, {window: win, location: new URL('http://example.test:8899/'), URL, Request});
  await win.fetch('/api/sessions?order=recent');
  assert.equal(calls.length, 1);
});
