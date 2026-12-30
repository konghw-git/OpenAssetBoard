import test from 'node:test';
import assert from 'node:assert/strict';
import os from 'node:os';
import path from 'node:path';
import { mkdtemp, rm } from 'node:fs/promises';
import { createApp } from '../server.mjs';

async function startServer(options) {
  const server = createApp(options);
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  return {
    base: `http://127.0.0.1:${port}`,
    close: () => new Promise((resolve) => server.close(resolve)),
  };
}

function mockUpstream(overrides = {}) {
  let refreshes = 0;
  const fetcher = async (url, init = {}) => {
    const pathname = new URL(url).pathname;
    if (overrides[pathname]) return overrides[pathname](url, init);
    if (pathname === '/v1/auth/login') {
      return new Response(JSON.stringify({
        user: { id: 'u1', username: 'alice' },
        accessToken: 'acc-1',
        refreshToken: 'ref-1',
        expiresIn: 600,
      }), { status: 200, headers: { 'Content-Type': 'application/json' } });
    }
    if (pathname === '/v1/auth/refresh') {
      refreshes += 1;
      return new Response(JSON.stringify({
        accessToken: `acc-${refreshes + 1}`,
        refreshToken: `ref-${refreshes + 1}`,
        expiresIn: 600,
      }), { status: 200, headers: { 'Content-Type': 'application/json' } });
    }
    if (pathname === '/v1/auth/logout') {
      return new Response(JSON.stringify({ ok: true }), { status: 200 });
    }
    if (pathname === '/v1/me') {
      return new Response(JSON.stringify({ id: 'u1', username: 'alice' }), { status: 200 });
    }
    if (pathname === '/v1/sync/meta') {
      return new Response(JSON.stringify({ revision: 7, formatVersion: 17, schemaVersion: 15 }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      });
    }
    if (pathname === '/v1/sync') {
      return new Response(JSON.stringify({ groups: [], accounts: [] }), {
        status: 200,
        headers: { 'Content-Type': 'application/json', 'x-revision': '7' },
      });
    }
    return new Response(JSON.stringify({ error: { message: 'not found' } }), { status: 404 });
  };
  return { fetcher, getRefreshes: () => refreshes };
}

test('rejects insecure non-loopback upstream URL', () => {
  assert.throws(() => createApp({ upstream: 'http://example.com' }));
});

test('serves dashboard static assets with strict CSP and blocks server source', async () => {
  const { fetcher } = mockUpstream();
  const srv = await startServer({ upstream: 'http://127.0.0.1:18090', fetcher });
  try {
    const home = await fetch(`${srv.base}/`);
    assert.equal(home.status, 200);
    assert.match(home.headers.get('content-security-policy') || '', /default-src 'self'/);
    assert.equal(home.headers.get('x-content-type-options'), 'nosniff');
    assert.match(await home.text(), /日盈 · 资产看板/);

    const leak = await fetch(`${srv.base}/../server.mjs`);
    assert.equal(leak.status, 404);

    // Ensure zero inline style= attributes so strict `style-src 'self'` CSP never drops visuals.
    const indexHtml = await (await fetch(`${srv.base}/`)).text();
    const appJs = await (await fetch(`${srv.base}/app.js`)).text();
    const ledgerJs = await (await fetch(`${srv.base}/ledger.js`)).text();
    assert.doesNotMatch(indexHtml, /\bstyle\s*=/i);
    assert.doesNotMatch(appJs, /\bstyle\s*=/i);
    assert.doesNotMatch(ledgerJs, /\bstyle\s*=/i);

    // Ensure frontend fixes for IME search composition, multi-currency (zero hardcoded ¥ literals in app.js),
    // and multi-period comparisons are wired in.
    assert.match(appJs, /compositionstart/);
    assert.match(appJs, /compositionend/);
    assert.match(appJs, /accounts-list-body/);
    assert.doesNotMatch(appJs, /¥/);
  } finally {
    await srv.close();
  }
});

test('COOKIE_SECURE (secure: true) sets Secure cookie flag and enforces https Origin', async () => {
  const { fetcher } = mockUpstream();
  const srv = await startServer({ upstream: 'http://127.0.0.1:18090', fetcher, secure: true });
  try {
    const host = new URL(srv.base).host;
    // Plain http:// Origin must be rejected when secure: true
    const httpOrigin = await fetch(`${srv.base}/api/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Origin: `http://${host}`, 'X-Gain-Request': '1' },
      body: JSON.stringify({ username: 'alice', password: 'secret' }),
    });
    assert.equal(httpOrigin.status, 403);

    // https:// Origin succeeds and emits Secure cookie
    const httpsOrigin = await fetch(`${srv.base}/api/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Origin: `https://${host}`, 'X-Gain-Request': '1' },
      body: JSON.stringify({ username: 'alice', password: 'secret' }),
    });
    assert.equal(httpsOrigin.status, 200);
    assert.match(httpsOrigin.headers.get('set-cookie') || '', /;\s*Secure\b/);
  } finally {
    await srv.close();
  }
});

test('login sets HttpOnly cookie, allows read-only sync, and rejects all write/legacy endpoints', async () => {
  const { fetcher } = mockUpstream();
  const srv = await startServer({ upstream: 'http://127.0.0.1:18090', fetcher });
  try {
    // Reject cross-origin login
    const badOrigin = await fetch(`${srv.base}/api/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Origin: 'https://evil.example', 'X-Gain-Request': '1' },
      body: JSON.stringify({ username: 'alice', password: 'secret' }),
    });
    assert.equal(badOrigin.status, 403);

    // Legitimate login
    const login = await fetch(`${srv.base}/api/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Origin: srv.base, 'X-Gain-Request': '1' },
      body: JSON.stringify({ username: 'alice', password: 'secret' }),
    });
    assert.equal(login.status, 200);
    const cookieHeader = login.headers.get('set-cookie');
    assert.match(cookieHeader, /^gain_session=[a-f0-9]{64};/);
    assert.match(cookieHeader, /HttpOnly/);
    const cookie = cookieHeader.split(';')[0];
    const body = await login.json();
    assert.deepEqual(body, { user: { id: 'u1', username: 'alice' } });

    // Read-only GET /api/sync/meta & GET /api/sync succeed
    const meta = await fetch(`${srv.base}/api/sync/meta`, {
      headers: { Cookie: cookie, 'X-Gain-User': 'u1' },
    });
    assert.equal(meta.status, 200);
    assert.equal((await meta.json()).revision, 7);

    const sync = await fetch(`${srv.base}/api/sync`, {
      headers: { Cookie: cookie, 'X-Gain-User': 'u1' },
    });
    assert.equal(sync.status, 200);
    assert.equal(sync.headers.get('x-revision'), '7');

    // Mutating PUT /api/sync and removed endpoints (/api/ai, /api/password) are strictly rejected
    const putSync = await fetch(`${srv.base}/api/sync`, {
      method: 'PUT',
      headers: {
        Cookie: cookie,
        Origin: srv.base,
        'Content-Type': 'application/json',
        'X-Gain-Request': '1',
        'X-Gain-User': 'u1',
      },
      body: '{}',
    });
    assert.equal(putSync.status, 404);

    const aiCfg = await fetch(`${srv.base}/api/ai`, {
      headers: { Cookie: cookie, 'X-Gain-User': 'u1' },
    });
    assert.equal(aiCfg.status, 404);

    const pwd = await fetch(`${srv.base}/api/password`, {
      method: 'POST',
      headers: {
        Cookie: cookie,
        Origin: srv.base,
        'Content-Type': 'application/json',
        'X-Gain-Request': '1',
        'X-Gain-User': 'u1',
      },
      body: '{}',
    });
    assert.equal(pwd.status, 404);
  } finally {
    await srv.close();
  }
});

test('concurrent requests refresh an expired token once and persist session across restart', async () => {
  const dir = await mkdtemp(path.join(os.tmpdir(), 'gain-dash-'));
  const sessionFile = path.join(dir, 'sessions.json');
  const { fetcher, getRefreshes } = mockUpstream({
    '/v1/auth/login': async () => new Response(JSON.stringify({
      user: { id: 'u1', username: 'alice' },
      accessToken: 'expired-acc',
      refreshToken: 'ref-1',
      expiresIn: 0,
    }), { status: 200, headers: { 'Content-Type': 'application/json' } }),
  });

  const srv1 = await startServer({ upstream: 'http://127.0.0.1:18090', fetcher, sessionFile });
  let cookie;
  try {
    const login = await fetch(`${srv1.base}/api/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Origin: srv1.base, 'X-Gain-Request': '1' },
      body: JSON.stringify({ username: 'alice', password: 'secret' }),
    });
    cookie = login.headers.get('set-cookie').split(';')[0];

    const [r1, r2] = await Promise.all([
      fetch(`${srv1.base}/api/sync/meta`, { headers: { Cookie: cookie, 'X-Gain-User': 'u1' } }),
      fetch(`${srv1.base}/api/sync`, { headers: { Cookie: cookie, 'X-Gain-User': 'u1' } }),
    ]);
    assert.equal(r1.status, 200);
    assert.equal(r2.status, 200);
    assert.equal(getRefreshes(), 1);
    // Allow async session persistence to finish
    await new Promise((r) => setTimeout(r, 80));
  } finally {
    await srv1.close();
  }

  // Restart with same sessionFile and confirm session survives
  const srv2 = await startServer({ upstream: 'http://127.0.0.1:18090', fetcher, sessionFile });
  try {
    const session = await fetch(`${srv2.base}/api/session`, { headers: { Cookie: cookie } });
    assert.equal(session.status, 200);
    assert.equal((await session.json()).user.username, 'alice');
  } finally {
    await srv2.close();
    await rm(dir, { recursive: true, force: true });
  }
});

test('frontend app.js enforces 4 privacy masks, IME local search, details toggle sync, multi-period & currency switching', async () => {
  const localTs = (y, m, d, hh = 20) => new Date(y, m - 1, d, hh, 0, 0, 0).getTime();
  const now = Date.now();
  const day = 86400000;
  const oldSnapAt = now - 425 * day; // ~14 months ago
  const yestSnapAt = now - 1 * day;

  // Goal is ALREADY reached (netWorth 30,000 >= goal 20,000), and group sortOrder 0 has LESS money than sortOrder 1
  const snapshotPayload = {
    currencyCode: 'USD',
    netWorthGoal: 2000000,
    groups: [
      { id: 'g-small', name: '零钱组', isLiability: false, colorIndex: 0, sortOrder: 0 },
      { id: 'g-big', name: '主力理财组', isLiability: false, colorIndex: 4, sortOrder: 1 },
    ],
    accounts: [
      { id: 'a-small', groupId: 'g-small', name: '招行零钱卡', institution: '招商银行', kind: 'NORMAL', baselineAt: oldSnapAt, includeInTotal: true, isDisabled: false, sortOrder: 0 },
      { id: 'a-big', groupId: 'g-big', name: '稳健基金', institution: '天天基金', kind: 'INVESTMENT', baselineAt: oldSnapAt, baselineCost: 2000000, includeInTotal: true, isDisabled: false, sortOrder: 0 },
    ],
    valuations: [
      { id: 'v-s0', accountId: 'a-small', at: oldSnapAt, value: 300000, snapshotId: 's-old' },
      { id: 'v-b0', accountId: 'a-big', at: oldSnapAt, value: 1500000, snapshotId: 's-old' },
      { id: 'v-s1', accountId: 'a-small', at: yestSnapAt, value: 500000, snapshotId: 's-yest' },
      { id: 'v-b1', accountId: 'a-big', at: yestSnapAt, value: 2400000, snapshotId: 's-yest' },
    ],
    flows: [
      { id: 'f-food', kind: 'EXPENSE', fromAccountId: 'a-small', toAccountId: null, amount: 5000, category: 'food', note: '工作午餐', at: yestSnapAt + 3600000 },
      { id: 'f-ref', kind: 'INCOME', fromAccountId: null, toAccountId: 'a-small', amount: 105000, category: 'refund', offsetCategory: 'shopping', at: yestSnapAt + 7200000 },
    ],
    snapshots: [
      { id: 's-old', at: oldSnapAt },
      { id: 's-yest', at: yestSnapAt },
    ],
    snapshotItems: [
      { snapshotId: 's-old', accountId: 'a-small', valuationId: 'v-s0', included: true },
      { snapshotId: 's-old', accountId: 'a-big', valuationId: 'v-b0', included: true },
      { snapshotId: 's-yest', accountId: 'a-small', valuationId: 'v-s1', included: true },
      { snapshotId: 's-yest', accountId: 'a-big', valuationId: 'v-b1', included: true },
    ],
  };

  // Minimal zero-dependency DOM harness for app.js
  const storage = new Map();
  const docListeners = new Map();
  let appRenders = 0;
  let searchInputEl = null;
  let toggleAllBtnEl = null;
  let detailsEls = [];

  function parseAccountsBody(html) {
    detailsEls = [];
    const re = /<details\s+class="group-block"([^>]*)>/g;
    let m;
    while ((m = re.exec(html)) !== null) {
      const attrs = m[1];
      const gid = attrs.match(/data-group-id="([^"]+)"/)?.[1];
      const dis = attrs.match(/data-disabled-group="([^"]+)"/)?.[1];
      const open = /\bopen\b/.test(attrs);
      const listeners = [];
      detailsEls.push({
        open,
        dataset: { ...(gid ? { groupId: gid } : {}), ...(dis ? { disabledGroup: dis } : {}) },
        addEventListener(type, fn) { if (type === 'toggle') listeners.push(fn); },
        dispatchToggle() { listeners.forEach((fn) => fn()); },
      });
    }
  }

  const accountsBodyEl = {
    _html: '',
    get innerHTML() { return this._html; },
    set innerHTML(v) {
      this._html = String(v);
      parseAccountsBody(this._html);
    },
    querySelectorAll(sel) {
      return sel === 'details.group-block' ? detailsEls : [];
    },
  };

  const appEl = {
    _html: '',
    get innerHTML() { return this._html; },
    set innerHTML(v) {
      appRenders += 1;
      this._html = String(v);
      if (this._html.includes('id="account-search"')) {
        const valMatch = this._html.match(/id="account-search"\s+value="([^"]*)"/);
        const listeners = new Map();
        searchInputEl = {
          value: valMatch ? valMatch[1] : '',
          addEventListener(type, fn) {
            const list = listeners.get(type) || [];
            list.push(fn);
            listeners.set(type, list);
          },
          dispatch(type, extra = {}) {
            (listeners.get(type) || []).forEach((fn) => fn({ target: searchInputEl, ...extra }));
          },
        };
      } else {
        searchInputEl = null;
      }
      if (this._html.includes('id="toggle-all-btn"')) {
        const txt = this._html.match(/id="toggle-all-btn"[^>]*>([^<]*)</)?.[1] || '';
        toggleAllBtnEl = { textContent: txt, hidden: false };
      } else {
        toggleAllBtnEl = null;
      }
      const bodyMatch = this._html.match(/<div id="accounts-list-body">([\s\S]*?)<\/section>/);
      if (bodyMatch) {
        accountsBodyEl.innerHTML = bodyMatch[1];
      }
    },
  };

  const sheetEl = {
    open: false,
    innerHTML: '',
    showModal() { this.open = true; },
    close() { this.open = false; },
    addEventListener() {},
  };
  const toastEl = { textContent: '', classList: { add() {}, remove() {} } };
  const navStatusEl = { innerHTML: '' };
  const navBarEl = { classList: { toggle() {} } };

  const prevGlobals = {
    window: globalThis.window,
    document: globalThis.document,
    localStorage: globalThis.localStorage,
    matchMedia: globalThis.matchMedia,
    fetch: globalThis.fetch,
  };

  globalThis.localStorage = {
    getItem: (k) => (storage.has(k) ? storage.get(k) : null),
    setItem: (k, v) => storage.set(k, String(v)),
  };
  globalThis.matchMedia = () => ({ matches: false, addEventListener() {} });
  globalThis.window = { scrollY: 0, addEventListener() {} };
  globalThis.document = {
    hidden: false,
    documentElement: { dataset: {} },
    addEventListener(type, fn) { docListeners.set(type, fn); },
    querySelector(sel) {
      if (sel === '#app') return appEl;
      if (sel === '#sheet') return sheetEl;
      if (sel === '#toast') return toastEl;
      if (sel === '#nav-status') return navStatusEl;
      if (sel === '#nav-bar') return navBarEl;
      if (sel === '#account-search') return searchInputEl;
      if (sel === '#accounts-list-body') return accountsBodyEl;
      if (sel === '#toggle-all-btn') return toggleAllBtnEl;
      if (sel === '#login-form' || sel === '#username' || sel === '#password') {
        return { value: '', focus() {}, addEventListener() {} };
      }
      return null;
    },
  };

  globalThis.fetch = async (url) => {
    if (url === '/api/session') {
      return new Response(JSON.stringify({ user: { id: 'u1', username: 'alice' } }), { status: 200 });
    }
    if (url === '/api/sync/meta') {
      return new Response(JSON.stringify({ revision: 3 }), { status: 200 });
    }
    if (url === '/api/sync') {
      return new Response(JSON.stringify(snapshotPayload), {
        status: 200,
        headers: { 'x-revision': '3' },
      });
    }
    if (url === '/api/logout') {
      return new Response(JSON.stringify({ ok: true }), { status: 200 });
    }
    return new Response('{}', { status: 404 });
  };

  const clickAction = async (dataset) => {
    const handler = docListeners.get('click');
    await handler({
      target: {
        closest: (sel) => (sel === '[data-action]' ? { dataset } : null),
      },
    });
  };

  try {
    await import(`../public/app.js?t=${Date.now()}`);
    // Wait for bootstrap session + fetchAssets microtasks
    await new Promise((r) => setTimeout(r, 40));

    // 1. Multi-currency from snapshot (USD -> $) and multi-period pills ('昨日' & '近1年', never '上周')
    assert.match(appEl.innerHTML, /\$/);
    assert.match(appEl.innerHTML, /data-period="yesterday"/);
    assert.match(appEl.innerHTML, /data-period="year"/);
    assert.doesNotMatch(appEl.innerHTML, /data-period="week"/);
    assert.match(appEl.innerHTML, /目标已达成/);

    // Before hidden: allocation card sorts by value descending (主力理财组 before 零钱组)
    const allocStartBefore = appEl.innerHTML.indexOf('id="alloc-card"');
    assert.ok(allocStartBefore >= 0);
    const allocHtmlBefore = appEl.innerHTML.slice(allocStartBefore);
    assert.ok(allocHtmlBefore.indexOf('主力理财组') < allocHtmlBefore.indexOf('零钱组'));

    // 2. IME composition search: never destroys #account-search or re-renders appEl
    const preservedInputRef = searchInputEl;
    const rendersBeforeSearch = appRenders;
    searchInputEl.dispatch('compositionstart');
    searchInputEl.value = 'zhao';
    searchInputEl.dispatch('input', { isComposing: true });
    // Composing in progress -> both accounts still visible, no DOM replacement
    assert.match(accountsBodyEl.innerHTML, /稳健基金/);
    searchInputEl.value = '招行';
    searchInputEl.dispatch('compositionend');
    assert.equal(appRenders, rendersBeforeSearch);
    assert.equal(searchInputEl, preservedInputRef);
    assert.match(accountsBodyEl.innerHTML, /招行零钱卡/);
    assert.doesNotMatch(accountsBodyEl.innerHTML, /稳健基金/);

    // Clear search
    searchInputEl.value = '';
    searchInputEl.dispatch('input', { isComposing: false });
    assert.match(accountsBodyEl.innerHTML, /稳健基金/);

    // 3. Expand / collapse toggle button stays in sync with manual <details> toggles
    assert.equal(toggleAllBtnEl.textContent, '全部收起');
    detailsEls[0].open = false;
    detailsEls[0].dispatchToggle();
    assert.equal(toggleAllBtnEl.textContent, '全部展开');
    detailsEls[0].open = true;
    detailsEls[0].dispatchToggle();
    assert.equal(toggleAllBtnEl.textContent, '全部收起');

    // 4. Account detail modal shows bill category & refund offset labels
    await clickAction({ action: 'account', id: 'a-small' });
    assert.equal(sheetEl.open, true);
    assert.match(sheetEl.innerHTML, /支出 · 餐饮/);
    assert.match(sheetEl.innerHTML, /退款 · 冲销购物/);
    await clickAction({ action: 'close-sheet' });

    // 5. Switch Hero period pill & open movements modal
    await clickAction({ action: 'select-period', period: 'year' });
    await clickAction({ action: 'movements', period: 'year' });
    assert.equal(sheetEl.open, true);
    assert.match(sheetEl.innerHTML, /资产变化对比/);

    // 6. Privacy mode (state.hidden = true) seals ALL 4 leak vectors
    await clickAction({ action: 'privacy' });
    // Leak #1: Donut uses uniform placeholder, zero progress rect bars, and sortOrder instead of value rank
    assert.match(appEl.innerHTML, /donut-placeholder/);
    assert.doesNotMatch(appEl.innerHTML, /donut-seg/);
    assert.doesNotMatch(appEl.innerHTML, /alloc-fill-rect/);
    const allocStart = appEl.innerHTML.indexOf('id="alloc-card"');
    const allocHtml = appEl.innerHTML.slice(allocStart);
    assert.ok(allocHtml.indexOf('零钱组') < allocHtml.indexOf('主力理财组'));

    // Leak #2: Neither main trend chart nor account detail chart renders real .trend-line curves
    assert.match(appEl.innerHTML, /chart-hidden-placeholder/);
    assert.doesNotMatch(appEl.innerHTML, /trend-line/);
    await clickAction({ action: 'account', id: 'a-big' });
    assert.match(sheetEl.innerHTML, /chart-hidden-placeholder/);
    assert.doesNotMatch(sheetEl.innerHTML, /trend-line/);

    // Leak #3: Goal reached status words are completely hidden
    assert.doesNotMatch(appEl.innerHTML, /目标已达成/);
    assert.doesNotMatch(appEl.innerHTML, /已达成/);
    assert.doesNotMatch(appEl.innerHTML, /继续保持稳健积累/);

    // Leak #4: Currency symbol prefixes ($, ¥, €, £) are never leaked when hidden
    assert.doesNotMatch(appEl.innerHTML, /[$¥€£]/);
    assert.doesNotMatch(sheetEl.innerHTML, /[$¥€£]/);
    assert.match(appEl.innerHTML, /••••/);

    // 7. Currency switching works cleanly after unhiding
    await clickAction({ action: 'privacy' });
    await clickAction({ action: 'currency' }); // USD -> JPY (JP¥)
    assert.match(appEl.innerHTML, /JP¥/);

    // Cleanup polling interval via logout
    await clickAction({ action: 'logout' });
  } finally {
    try { await clickAction({ action: 'logout' }); } catch {}
    globalThis.window = prevGlobals.window;
    globalThis.document = prevGlobals.document;
    globalThis.localStorage = prevGlobals.localStorage;
    globalThis.matchMedia = prevGlobals.matchMedia;
    globalThis.fetch = prevGlobals.fetch;
  }
});
