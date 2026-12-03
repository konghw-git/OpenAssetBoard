import http from 'node:http';
import { randomBytes, randomUUID } from 'node:crypto';
import { mkdir, readFile, rename, writeFile } from 'node:fs/promises';
import { existsSync, readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import { isIP } from 'node:net';

const root = path.resolve(fileURLToPath(new URL('./public/', import.meta.url)));
const LIMIT = 32 * 1024 * 1024;
const SESSION_AGE_SEC = 365 * 24 * 3600;
const SESSION_TTL_MS = SESSION_AGE_SEC * 1000;
const DEFAULT_AI_BASE = 'https://dashscope.aliyuncs.com/compatible-mode/v1';
const DEFAULT_AI_MODEL = 'qwen-plus';
const types = {'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8','.css':'text/css; charset=utf-8','.svg':'image/svg+xml','.json':'application/json','.webmanifest':'application/manifest+json'};

function normalizeAiBase(raw) {
  let u = (raw || '').trim().replace(/\/+$/, '');
  if (!u) u = DEFAULT_AI_BASE;
  if (u.endsWith('/chat/completions')) u = u.slice(0, -'/chat/completions'.length);
  if (/^https:\/\/api\.deepseek\.com$/i.test(u) || /^https:\/\/api\.openai\.com$/i.test(u) || /^https:\/\/api\.siliconflow\.cn$/i.test(u)) u += '/v1';
  let parsed;
  try { parsed = new URL(u); } catch { throw Object.assign(Error('AI 接口地址格式不正确'), {status: 400}); }
  if (parsed.protocol !== 'https:') throw Object.assign(Error('AI 接口地址必须使用 HTTPS'), {status: 400});
  const host = parsed.hostname.toLowerCase().replace(/^\[|\]$/g, '');
  if (host === 'localhost' || host.endsWith('.local') || host.endsWith('.internal') || isPrivateHost(host)) {
    throw Object.assign(Error('不支持内网或本机 AI 接口地址'), {status: 400});
  }
  return u;
}

function isPrivateHost(h) {
  const kind = isIP(h);
  if (!kind) return false;
  if (kind === 6) return h === '::1' || h.startsWith('fc') || h.startsWith('fd') || h.startsWith('fe80');
  const [a, b] = h.split('.').map(Number);
  return a === 0 || a === 10 || a === 127 || a === 169 && b === 254 || a === 172 && b >= 16 && b <= 31 || a === 192 && b === 168 || a === 100 && b >= 64 && b <= 127;
}

export function createApp({upstream = 'https://gain.magnusk.top', fetcher = fetch, secure = false, trustProxy = false, sessionFile = ''} = {}) {
  const target = new URL(upstream);
  if (target.protocol !== 'https:' && !(target.protocol === 'http:' && ['localhost','127.0.0.1','[::1]'].includes(target.hostname))) throw Error('Upstream must use HTTPS, except on loopback');
  const sessions = new Map();
  if (sessionFile && existsSync(sessionFile)) {
    try {
      const saved = JSON.parse(readFileSync(sessionFile, 'utf8'));
      const now = Date.now();
      for (const [id, s] of Object.entries(saved)) {
        if (s && s.refreshToken && s.user?.id && s.until > now) sessions.set(id, {...s, refreshing: null});
      }
    } catch {}
  }
  let persistChain = Promise.resolve();
  function persistSessions() {
    if (!sessionFile) return;
    const dump = {};
    const now = Date.now();
    for (const [id, s] of sessions) {
      if (s.until > now) {
        const {refreshing, ...rest} = s;
        dump[id] = rest;
      }
    }
    const payload = JSON.stringify(dump);
    persistChain = persistChain.then(async () => {
      await mkdir(path.dirname(sessionFile), {recursive: true, mode: 0o700});
      const tmp = `${sessionFile}.${process.pid}.${randomBytes(4).toString('hex')}.tmp`;
      await writeFile(tmp, payload, {mode: 0o600});
      await rename(tmp, sessionFile);
    }).catch(() => {});
  }

  const cookie = (sid, age = SESSION_AGE_SEC) => `gain_session=${sid}; Path=/; HttpOnly; SameSite=Strict; Max-Age=${age}${secure ? '; Secure' : ''}`;
  const json = (res, status, data) => { res.writeHead(status, {'Content-Type':'application/json'}); res.end(JSON.stringify(data)); };
  async function request(route, options = {}, timeoutMs = 30000) {
    return fetcher(new URL(route, target), {...options, redirect:'error', signal:AbortSignal.timeout(timeoutMs)});
  }
  async function body(req, max = LIMIT) {
    let n = 0; const chunks = [];
    for await (const chunk of req) { n += chunk.length; if (n > max) throw Object.assign(Error('请求内容过大'), {status:413}); chunks.push(chunk); }
    return Buffer.concat(chunks).toString('utf8');
  }
  async function rotate(s) {
    if (!s.refreshing) s.refreshing = (async () => {
      if (!s.pendingAttempt) { s.pendingAttempt = randomUUID(); persistSessions(); }
      const r = await request('/v1/auth/refresh', {
        method: 'POST',
        headers: {'Content-Type': 'application/json', 'Idempotency-Key': s.pendingAttempt},
        body: JSON.stringify({refreshToken: s.refreshToken}),
      });
      if (!r.ok) {
        if (r.status === 401 || r.status === 403) {
          s.expired = true;
          throw Object.assign(Error('登录已过期，请重新登录'), {status: 401});
        }
        throw Object.assign(Error('同步服务暂时不可用，请稍后重试'), {status: 502});
      }
      Object.assign(s, await r.json());
      s.pendingAttempt = null;
      s.expires = Date.now() + s.expiresIn * 1000;
      s.until = Date.now() + SESSION_TTL_MS;
      persistSessions();
    })().finally(() => { s.refreshing = null; });
    return s.refreshing;
  }
  async function authorized(s, route, options = {}) {
    if (!s.accessToken || s.expires < Date.now() + 10000) await rotate(s);
    const send = () => request(route, {...options, headers:{...options.headers, Authorization:`Bearer ${s.accessToken}`}});
    let r = await send();
    if (r.status === 401) { await rotate(s); r = await send(); }
    return r;
  }
  return http.createServer(async (req, res) => {
    res.setHeader('Cache-Control','no-store');
    res.setHeader('X-Content-Type-Options','nosniff');
    res.setHeader('Referrer-Policy','no-referrer');
    res.setHeader('Content-Security-Policy',"default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
    try {
      const url = new URL(req.url, 'http://localhost');
      if (url.pathname.startsWith('/api/')) {
        if (!['GET','HEAD'].includes(req.method)) {
          const expected = `${secure ? 'https' : 'http'}://${req.headers.host}`;
          if (req.headers.origin !== expected || req.headers['x-gain-request'] !== '1') return json(res,403,{error:{message:'请求来源不合法'}});
          if (!req.headers['content-type']?.startsWith('application/json')) return json(res,415,{error:{message:'需要 JSON 请求'}});
        }
        for (const [id,s] of sessions) if (s.until < Date.now() || s.expired) sessions.delete(id);
        const sid = req.headers.cookie?.match(/(?:^|;\s*)gain_session=([a-f0-9]{64})(?:;|$)/)?.[1];
        const s = sessions.get(sid);
        if (url.pathname === '/api/login' && req.method === 'POST') {
          if (sessions.size >= 10000) return json(res,503,{error:{message:'会话已满，请稍后重试'}});
          const input = JSON.parse(await body(req,4096));
          const headers = {'Content-Type':'application/json'};
          const clientIP = req.headers['x-gain-client-ip'];
          if (trustProxy && ['127.0.0.1','::1','::ffff:127.0.0.1'].includes(req.socket.remoteAddress) && typeof clientIP === 'string' && isIP(clientIP)) headers['X-Forwarded-For'] = clientIP;
          const r = await request('/v1/auth/login',{method:'POST',headers,body:JSON.stringify({username:input.username,password:input.password})});
          const data = await r.json();
          if (!r.ok) { if (r.status === 429 && r.headers.has('retry-after')) res.setHeader('Retry-After',r.headers.get('retry-after')); return json(res,r.status,data); }
          if (s) { await request('/v1/auth/logout',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({refreshToken:s.refreshToken})}).catch(() => {}); sessions.delete(sid); }
          const id = randomBytes(32).toString('hex');
          sessions.set(id,{...data, expires:Date.now()+data.expiresIn*1000, until:Date.now()+SESSION_TTL_MS});
          persistSessions();
          res.setHeader('Set-Cookie',cookie(id));
          return json(res,200,{user:data.user});
        }
        if (!s) return json(res,401,{error:{message:'请先登录'}});
        if (url.pathname !== '/api/session' && req.headers['x-gain-user'] !== s.user.id) return json(res,401,{error:{message:'登录账号已变更，请重新登录后继续'}});
        // Slide session window and cookie so regular usage never hits a fixed wall.
        if (s.until - Date.now() < SESSION_TTL_MS - 86400000) {
          s.until = Date.now() + SESSION_TTL_MS;
          res.setHeader('Set-Cookie', cookie(sid));
          persistSessions();
        }
        if (url.pathname === '/api/session' && req.method === 'GET') {
          const r = await authorized(s,'/v1/me');
          if (!r.ok) return json(res,r.status === 401 ? 401 : 502,{error:{message:r.status === 401 ? '登录已过期' : '同步服务暂时不可用'}});
          return json(res,200,{user:s.user});
        }
        if (url.pathname === '/api/logout' && req.method === 'POST') {
          const r = await request('/v1/auth/logout',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({refreshToken:s.refreshToken})});
          if (!r.ok && r.status !== 401) return json(res,502,{error:{message:'退出失败，请重试'}});
          sessions.delete(sid); persistSessions(); res.setHeader('Set-Cookie',cookie('',0)); return json(res,200,{ok:true});
        }
        if (url.pathname === '/api/password' && req.method === 'POST') {
          const payload = await body(req,4096);
          const r = await authorized(s,'/v1/auth/password',{method:'POST',headers:{'Content-Type':'application/json'},body:payload});
          const data = await r.json();
          if (!r.ok) return json(res,r.status,data);
          Object.assign(s,data,{expires:Date.now()+data.expiresIn*1000, until:Date.now()+SESSION_TTL_MS});
          sessions.delete(sid);
          const next = randomBytes(32).toString('hex'); sessions.set(next,s); persistSessions(); res.setHeader('Set-Cookie',cookie(next));
          return json(res,200,{user:s.user});
        }
        if (url.pathname === '/api/ai' && (req.method === 'GET' || req.method === 'PUT')) {
          const payload = req.method === 'PUT' ? await body(req, 65536) : undefined;
          const r = await authorized(s, '/v1/me/ai', {method: req.method, headers: payload ? {'Content-Type': 'application/json'} : {}, ...(payload ? {body: payload} : {})});
          if (r.status === 404) return json(res, 200, {configured: false, baseUrl: '', model: '', updatedAt: 0});
          const data = await r.json();
          if (!r.ok) return json(res, r.status, data);
          const key = data.apiKey || '';
          const masked = key ? (key.length > 8 ? `${key.slice(0, 4)}••••${key.slice(-4)}` : '••••') : '';
          return json(res, 200, {configured: Boolean(key), maskedKey: masked, baseUrl: data.baseUrl || '', model: data.model || '', updatedAt: data.updatedAt || 0});
        }
        if (url.pathname === '/api/ai/chat' && req.method === 'POST') {
          const input = JSON.parse(await body(req, 512 * 1024));
          const cfgResp = await authorized(s, '/v1/me/ai', {method: 'GET'});
          const cfg = cfgResp.ok ? await cfgResp.json() : {};
          const apiKey = (typeof input.apiKey === 'string' && input.apiKey.trim()) ? input.apiKey.trim() : (cfg.apiKey || '').trim();
          if (!apiKey) return json(res, 400, {error: {message: '尚未绑定 API Key，请先在设置或 AI 助手里配置'}});
          const base = normalizeAiBase(typeof input.baseUrl === 'string' && input.baseUrl.trim() ? input.baseUrl : cfg.baseUrl);
          const model = ((typeof input.model === 'string' && input.model.trim()) ? input.model : (cfg.model || '')).trim() || DEFAULT_AI_MODEL;
          const messages = Array.isArray(input.messages) ? input.messages : [];
          if (!messages.length) return json(res, 400, {error: {message: '缺少对话内容'}});
          const upstreamAi = await fetcher(`${base}/chat/completions`, {
            method: 'POST',
            redirect: 'error',
            signal: AbortSignal.timeout(90000),
            headers: {'Content-Type': 'application/json', Authorization: `Bearer ${apiKey}`},
            body: JSON.stringify({model, messages, stream: false}),
          });
          const rawText = await upstreamAi.text();
          let parsed = null;
          try { parsed = JSON.parse(rawText); } catch {}
          if (!upstreamAi.ok) {
            const msg = upstreamAi.status === 401 || upstreamAi.status === 403 ? 'API Key 无效或已过期'
              : upstreamAi.status === 404 ? '接口地址或模型不存在，请检查 AI 配置'
              : upstreamAi.status === 429 ? '请求太频繁或额度不足，请稍后再试'
              : parsed?.error?.message || `AI 服务出错（HTTP ${upstreamAi.status}）`;
            return json(res, upstreamAi.status >= 500 ? 502 : 400, {error: {message: msg}});
          }
          const reply = (parsed?.choices?.[0]?.message?.content || '').trim();
          if (!reply) return json(res, 502, {error: {message: 'AI 没有返回内容'}});
          return json(res, 200, {reply});
        }
        if (!/^\/api\/sync(?:\/meta|\/revisions(?:\/\d+)?)?$/.test(url.pathname) || !(req.method === 'GET' || req.method === 'PUT' && url.pathname === '/api/sync')) return json(res,404,{error:{message:'接口不存在'}});
        const headers = {};
        for (const h of ['if-match','if-none-match','x-content-hash','content-type']) if (req.headers[h]) headers[h] = req.headers[h];
        const r = await authorized(s,url.pathname.replace('/api/','/v1/'),{method:req.method,headers,...(req.method==='PUT'?{body:await body(req)}:{})});
        for (const h of ['content-type','etag','x-revision','x-content-hash','x-format-version','x-schema-version','x-updated-at']) if (r.headers.has(h)) res.setHeader(h,r.headers.get(h));
        res.writeHead(r.status); res.end(Buffer.from(await r.arrayBuffer())); return;
      }
      if (req.method !== 'GET' && req.method !== 'HEAD') return json(res,405,{error:{message:'方法不支持'}});
      const name = decodeURIComponent(url.pathname === '/' ? '/index.html' : url.pathname);
      const file = path.resolve(root, `.${name}`);
      if (!file.startsWith(root + path.sep) || !types[path.extname(file)]) return json(res,404,{error:{message:'页面不存在'}});
      const data = await readFile(file);
      res.setHeader('Content-Type',types[path.extname(file)]); res.end(req.method==='HEAD'?undefined:data);
    } catch (e) {
      if (e?.status === 401) {
        const sid = req.headers.cookie?.match(/(?:^|;\s*)gain_session=([a-f0-9]{64})(?:;|$)/)?.[1];
        if (sid) { sessions.delete(sid); persistSessions(); }
      }
      json(res,e.status || (e.code==='ENOENT'?404:e instanceof SyntaxError?400:502),{error:{message:e.status?e.message:e.code==='ENOENT'?'页面不存在':e instanceof SyntaxError?'数据格式不正确':'无法连接同步服务，请稍后重试'}});
    }
  });
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const port = Number(process.env.PORT || 4173);
  const sessionFile = process.env.SESSION_FILE || '';
  createApp({upstream:process.env.ASSETBOARD_UPSTREAM,secure:process.env.COOKIE_SECURE==='1',trustProxy:process.env.TRUST_PROXY==='1',sessionFile}).listen(port,process.env.HOST || '127.0.0.1',() => console.log(`日盈 Web: http://127.0.0.1:${port}`));
}
