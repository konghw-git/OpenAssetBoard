import http from 'node:http';
import { randomBytes, randomUUID } from 'node:crypto';
import { mkdir, readFile, rename, writeFile } from 'node:fs/promises';
import { existsSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import { isIP } from 'node:net';

const root = path.resolve(fileURLToPath(new URL('./public/', import.meta.url)));
const LOGIN_BODY_LIMIT = 4096;
const SESSION_AGE_SEC = 365 * 24 * 3600;
const SESSION_TTL_MS = SESSION_AGE_SEC * 1000;
const MAX_SESSIONS = 10000;

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
};

const CSP = [
  "default-src 'self'",
  "script-src 'self'",
  "style-src 'self'",
  "img-src 'self' data:",
  "connect-src 'self'",
  "object-src 'none'",
  "base-uri 'none'",
  "frame-ancestors 'none'",
  "form-action 'self'",
].join('; ');

/**
 * Read-only web proxy for the Gain Asset Dashboard.
 * Proxies authentication (/api/login, /api/logout, /api/session) and read-only cloud snapshot
 * fetches (GET /api/sync, GET /api/sync/meta). All mutating sync endpoints are intentionally absent.
 */
export function createApp({
  upstream = 'https://gain.magnusk.top',
  fetcher = fetch,
  secure = false,
  trustProxy = false,
  sessionFile = '',
} = {}) {
  const target = new URL(upstream);
  const isLoopback = ['localhost', '127.0.0.1', '[::1]'].includes(target.hostname);
  if (target.protocol !== 'https:' && !(target.protocol === 'http:' && isLoopback)) {
    throw Error('Upstream must use HTTPS, except on loopback');
  }

  const sessions = new Map();
  if (sessionFile && existsSync(sessionFile)) {
    try {
      const saved = JSON.parse(readFileSync(sessionFile, 'utf8'));
      const now = Date.now();
      for (const [id, s] of Object.entries(saved)) {
        if (s && s.refreshToken && s.user?.id && s.until > now) {
          sessions.set(id, { ...s, refreshing: null });
        }
      }
    } catch { /* ignore unreadable session cache */ }
  }

  let persistChain = Promise.resolve();
  function persistSessions() {
    if (!sessionFile) return;
    const dump = {};
    const now = Date.now();
    for (const [id, s] of sessions) {
      if (s.until > now && !s.expired) {
        const { refreshing, ...rest } = s;
        dump[id] = rest;
      }
    }
    const payload = JSON.stringify(dump);
    persistChain = persistChain.then(async () => {
      await mkdir(path.dirname(sessionFile), { recursive: true, mode: 0o700 });
      const tmp = `${sessionFile}.${process.pid}.${randomBytes(4).toString('hex')}.tmp`;
      await writeFile(tmp, payload, { mode: 0o600 });
      await rename(tmp, sessionFile);
    }).catch(() => {});
  }

  const makeCookie = (sid, age = SESSION_AGE_SEC) =>
    `gain_session=${sid}; Path=/; HttpOnly; SameSite=Strict; Max-Age=${age}${secure ? '; Secure' : ''}`;

  const sendJson = (res, status, data) => {
    res.writeHead(status, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify(data));
  };

  async function upstreamFetch(route, options = {}, timeoutMs = 30000) {
    return fetcher(new URL(route, target), {
      ...options,
      redirect: 'error',
      signal: AbortSignal.timeout(timeoutMs),
    });
  }

  async function readBody(req, max = LOGIN_BODY_LIMIT) {
    let size = 0;
    const chunks = [];
    for await (const chunk of req) {
      size += chunk.length;
      if (size > max) throw Object.assign(Error('请求内容过大'), { status: 413 });
      chunks.push(chunk);
    }
    return Buffer.concat(chunks).toString('utf8');
  }

  async function rotate(session) {
    if (!session.refreshing) {
      session.refreshing = (async () => {
        if (!session.pendingAttempt) {
          session.pendingAttempt = randomUUID();
          persistSessions();
        }
        const r = await upstreamFetch('/v1/auth/refresh', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'Idempotency-Key': session.pendingAttempt,
          },
          body: JSON.stringify({ refreshToken: session.refreshToken }),
        });
        if (!r.ok) {
          if (r.status === 401 || r.status === 403) {
            session.expired = true;
            throw Object.assign(Error('登录已过期，请重新登录'), { status: 401 });
          }
          throw Object.assign(Error('同步服务暂时不可用，请稍后重试'), { status: 502 });
        }
        Object.assign(session, await r.json());
        session.pendingAttempt = null;
        session.expires = Date.now() + session.expiresIn * 1000;
        session.until = Date.now() + SESSION_TTL_MS;
        persistSessions();
      })().finally(() => { session.refreshing = null; });
    }
    return session.refreshing;
  }

  async function authorized(session, route, options = {}) {
    if (!session.accessToken || session.expires < Date.now() + 10000) {
      await rotate(session);
    }
    const call = () => upstreamFetch(route, {
      ...options,
      headers: { ...options.headers, Authorization: `Bearer ${session.accessToken}` },
    });
    let r = await call();
    if (r.status === 401) {
      await rotate(session);
      r = await call();
    }
    return r;
  }

  return http.createServer(async (req, res) => {
    res.setHeader('Cache-Control', 'no-store');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('Referrer-Policy', 'no-referrer');
    res.setHeader('Content-Security-Policy', CSP);

    try {
      const url = new URL(req.url, 'http://localhost');

      if (url.pathname.startsWith('/api/')) {
        if (!['GET', 'HEAD'].includes(req.method)) {
          const expected = `${secure ? 'https' : 'http'}://${req.headers.host}`;
          if (req.headers.origin !== expected || req.headers['x-gain-request'] !== '1') {
            return sendJson(res, 403, { error: { message: '请求来源不合法' } });
          }
          if (!req.headers['content-type']?.startsWith('application/json')) {
            return sendJson(res, 415, { error: { message: '需要 JSON 请求' } });
          }
        }

        const now = Date.now();
        for (const [id, item] of sessions) {
          if (item.until < now || item.expired) sessions.delete(id);
        }

        const sid = req.headers.cookie?.match(/(?:^|;\s*)gain_session=([a-f0-9]{64})(?:;|$)/)?.[1];
        const session = sessions.get(sid);

        if (url.pathname === '/api/login' && req.method === 'POST') {
          if (sessions.size >= MAX_SESSIONS) {
            return sendJson(res, 503, { error: { message: '会话已满，请稍后重试' } });
          }
          const input = JSON.parse(await readBody(req, LOGIN_BODY_LIMIT));
          const headers = { 'Content-Type': 'application/json' };
          const clientIP = req.headers['x-gain-client-ip'];
          const fromLoopback = ['127.0.0.1', '::1', '::ffff:127.0.0.1'].includes(req.socket.remoteAddress);
          if (trustProxy && fromLoopback && typeof clientIP === 'string' && isIP(clientIP)) {
            headers['X-Forwarded-For'] = clientIP;
          }
          const r = await upstreamFetch('/v1/auth/login', {
            method: 'POST',
            headers,
            body: JSON.stringify({ username: input.username, password: input.password }),
          });
          const data = await r.json();
          if (!r.ok) {
            if (r.status === 429 && r.headers.has('retry-after')) {
              res.setHeader('Retry-After', r.headers.get('retry-after'));
            }
            return sendJson(res, r.status, data);
          }
          if (session) {
            await upstreamFetch('/v1/auth/logout', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({ refreshToken: session.refreshToken }),
            }).catch(() => {});
            sessions.delete(sid);
          }
          const id = randomBytes(32).toString('hex');
          sessions.set(id, {
            ...data,
            expires: Date.now() + data.expiresIn * 1000,
            until: Date.now() + SESSION_TTL_MS,
          });
          persistSessions();
          res.setHeader('Set-Cookie', makeCookie(id));
          return sendJson(res, 200, { user: data.user });
        }

        if (!session) return sendJson(res, 401, { error: { message: '请先登录' } });
        if (url.pathname !== '/api/session' && req.headers['x-gain-user'] !== session.user.id) {
          return sendJson(res, 401, { error: { message: '登录账号已变更，请重新登录后继续' } });
        }

        if (session.until - now < SESSION_TTL_MS - 86400000) {
          session.until = now + SESSION_TTL_MS;
          res.setHeader('Set-Cookie', makeCookie(sid));
          persistSessions();
        }

        if (url.pathname === '/api/session' && req.method === 'GET') {
          const r = await authorized(session, '/v1/me');
          if (!r.ok) {
            return sendJson(res, r.status === 401 ? 401 : 502, {
              error: { message: r.status === 401 ? '登录已过期' : '同步服务暂时不可用' },
            });
          }
          return sendJson(res, 200, { user: session.user });
        }

        if (url.pathname === '/api/logout' && req.method === 'POST') {
          const r = await upstreamFetch('/v1/auth/logout', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ refreshToken: session.refreshToken }),
          });
          if (!r.ok && r.status !== 401) {
            return sendJson(res, 502, { error: { message: '退出失败，请重试' } });
          }
          sessions.delete(sid);
          persistSessions();
          res.setHeader('Set-Cookie', makeCookie('', 0));
          return sendJson(res, 200, { ok: true });
        }

        // Read-only cloud asset snapshot endpoints only.
        if (req.method === 'GET' && (url.pathname === '/api/sync' || url.pathname === '/api/sync/meta')) {
          const headers = {};
          if (req.headers['if-none-match']) headers['if-none-match'] = req.headers['if-none-match'];
          const r = await authorized(session, url.pathname.replace('/api/', '/v1/'), { method: 'GET', headers });
          for (const h of ['content-type', 'etag', 'x-revision', 'x-content-hash', 'x-format-version', 'x-schema-version', 'x-updated-at']) {
            if (r.headers.has(h)) res.setHeader(h, r.headers.get(h));
          }
          res.writeHead(r.status);
          res.end(Buffer.from(await r.arrayBuffer()));
          return;
        }

        return sendJson(res, 404, { error: { message: '接口不存在' } });
      }

      if (req.method !== 'GET' && req.method !== 'HEAD') {
        return sendJson(res, 405, { error: { message: '方法不支持' } });
      }

      const name = decodeURIComponent(url.pathname === '/' ? '/index.html' : url.pathname);
      const file = path.resolve(root, `.${name}`);
      const ext = path.extname(file);
      if (!file.startsWith(root + path.sep) || !MIME_TYPES[ext]) {
        return sendJson(res, 404, { error: { message: '页面不存在' } });
      }
      const data = await readFile(file);
      res.setHeader('Content-Type', MIME_TYPES[ext]);
      res.end(req.method === 'HEAD' ? undefined : data);
    } catch (e) {
      if (e?.status === 401) {
        const sid = req.headers.cookie?.match(/(?:^|;\s*)gain_session=([a-f0-9]{64})(?:;|$)/)?.[1];
        if (sid) {
          sessions.delete(sid);
          persistSessions();
        }
      }
      const status = e?.status || (e?.code === 'ENOENT' ? 404 : e instanceof SyntaxError ? 400 : 502);
      const message = e?.status
        ? e.message
        : e?.code === 'ENOENT'
          ? '页面不存在'
          : e instanceof SyntaxError
            ? '请求格式不正确'
            : '无法连接同步服务，请稍后重试';
      sendJson(res, status, { error: { message } });
    }
  });
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const port = Number(process.env.PORT || 4173);
  const host = process.env.HOST || '127.0.0.1';
  const sessionFile = process.env.SESSION_FILE || '';
  createApp({
    upstream: process.env.ASSETBOARD_UPSTREAM,
    secure: process.env.COOKIE_SECURE === '1',
    trustProxy: process.env.TRUST_PROXY === '1',
    sessionFile,
  }).listen(port, host, () => {
    console.log(`日盈资产看板: http://${host}:${port}`);
  });
}
