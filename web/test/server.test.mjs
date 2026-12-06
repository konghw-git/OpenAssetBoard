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
    const appJs = await (await fetch(`${srv.base}/app.js`)).text();
    assert.doesNotMatch(appJs, /\bstyle="/);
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
