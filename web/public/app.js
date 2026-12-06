import {
  buildAccountDetail,
  buildDashboard,
  filterHistoryByRange,
  formatCompactMoney,
  formatMoney,
  formatPercent,
  groupColor,
} from './ledger.js';

const $ = (sel, root = document) => root.querySelector(sel);
const appEl = $('#app');
const sheetEl = $('#sheet');
const toastEl = $('#toast');

const ICONS = {
  eye: '<svg class="chip-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/></svg>',
  eyeOff: '<svg class="chip-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M9.88 9.88a3 3 0 1 0 4.24 4.24"/><path d="M10.73 5.08A10.43 10.43 0 0 1 12 5c7 0 10 7 10 7a13.16 13.16 0 0 1-1.67 2.68"/><path d="M6.61 6.61A13.53 13.53 0 0 0 2 12s3 7 10 7a9.74 9.74 0 0 0 5.39-1.61"/><line x1="2" y1="2" x2="22" y2="22"/></svg>',
  refresh: '<svg class="chip-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12a9 9 0 1 1-2.64-6.36"/><polyline points="21 3 21 9 15 9"/></svg>',
  sun: '<svg class="chip-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41"/></svg>',
  moon: '<svg class="chip-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9z"/></svg>',
  auto: '<svg class="chip-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M12 3v18a9 9 0 0 0 0-18z" fill="currentColor" stroke="none" opacity="0.28"/></svg>',
  logout: '<svg class="chip-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><polyline points="16 17 21 12 16 7"/><line x1="21" y1="12" x2="9" y2="12"/></svg>',
  search: '<svg class="search-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/></svg>',
  chevDown: '<svg class="chev" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg>',
  chevRight: '<svg class="row-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="9 18 15 12 9 6"/></svg>',
  close: '<svg class="chip-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/></svg>',
};

const state = {
  user: null,
  dashboard: null,
  revision: 0,
  syncedAt: null,
  busy: false,
  error: '',
  // UI preferences (non-sensitive)
  theme: localStorage.getItem('gain-dash-theme') || 'system',
  hidden: localStorage.getItem('gain-dash-hidden') === '1',
  upIsRed: localStorage.getItem('gain-dash-up-red') !== '0',
  // View state
  range: 'all',
  metric: 'netWorth',
  query: '',
  allExpanded: true,
  expandedGroups: new Set(),
  pollTimer: null,
};

let toastTimer = null;

function esc(v) {
  return String(v ?? '').replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;',
  }[c]));
}

function isDarkActive() {
  if (state.theme === 'dark') return true;
  if (state.theme === 'light') return false;
  return matchMedia('(prefers-color-scheme: dark)').matches;
}

function applyAppearance() {
  document.documentElement.dataset.theme = isDarkActive() ? 'dark' : 'light';
  document.documentElement.dataset.upRed = state.upIsRed ? '1' : '0';
  const metaTheme = $('meta[name="theme-color"]');
  if (metaTheme) metaTheme.setAttribute('content', isDarkActive() ? '#0a110f' : '#eff3f1');
}

applyAppearance();
matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
  applyAppearance();
  if (state.dashboard) renderDashboard();
});

function showToast(msg) {
  clearTimeout(toastTimer);
  toastEl.textContent = msg;
  toastEl.classList.add('visible');
  toastTimer = setTimeout(() => toastEl.classList.remove('visible'), 3000);
}

function money(cents, opts) {
  if (state.hidden) return '••••';
  return formatMoney(cents, opts);
}

function compact(cents) {
  if (state.hidden) return '••••';
  return formatCompactMoney(cents);
}

function signClass(cents) {
  if (state.hidden || cents == null || cents === 0) return '';
  return cents > 0 ? 'gain-up' : 'gain-down';
}

function formatDateYMD(ms) {
  const d = new Date(ms);
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

function formatDateShort(ms) {
  const d = new Date(ms);
  return `${String(d.getFullYear()).slice(2)}/${d.getMonth() + 1}/${d.getDate()}`;
}

function formatRelativeDay(ms, now = Date.now()) {
  const diffDays = Math.floor((new Date(now).setHours(0, 0, 0, 0) - new Date(ms).setHours(0, 0, 0, 0)) / 86400000);
  if (diffDays <= 0) return '今天';
  if (diffDays === 1) return '昨天';
  if (diffDays < 30) return `${diffDays} 天前`;
  if (diffDays < 365) return `${Math.floor(diffDays / 30)} 个月前`;
  return `${Math.floor(diffDays / 365)} 年前`;
}

function formatMonths(months) {
  if (months < 12) return `${months} 个月`;
  const y = Math.floor(months / 12);
  const m = months % 12;
  return m ? `${y} 年 ${m} 个月` : `${y} 年`;
}

async function api(route, options = {}) {
  const res = await fetch(`/api${route}`, {
    ...options,
    credentials: 'same-origin',
    headers: {
      'Content-Type': 'application/json',
      'X-Gain-Request': '1',
      ...(state.user ? { 'X-Gain-User': state.user.id } : {}),
      ...options.headers,
    },
  });
  const text = await res.text();
  let value = null;
  try { value = text ? JSON.parse(text) : null; } catch {
    throw Error('服务器返回格式异常');
  }
  if (!res.ok) {
    const retry = Number(res.headers.get('retry-after'));
    const message = res.status === 429
      ? (retry > 0 ? `尝试过于频繁，请在 ${Math.ceil(retry / 60)} 分钟后重试` : '请求过于频繁，请稍后重试')
      : value?.error?.message || '请求失败';
    throw Object.assign(Error(message), { status: res.status });
  }
  return { value, revision: Number(res.headers.get('x-revision')) || 0 };
}

async function fetchAssets({ force = false, silent = false } = {}) {
  if (!state.user || state.busy) return;
  state.busy = true;
  if (!silent) renderNavStatus();
  try {
    const meta = await api('/sync/meta');
    const rev = Number(meta.value?.revision) || 0;
    if (rev === 0) {
      state.dashboard = buildDashboard({});
      state.revision = 0;
      state.syncedAt = Date.now();
      state.error = '';
      renderDashboard();
      return;
    }
    if (!force && state.dashboard && rev === state.revision) {
      state.syncedAt = Date.now();
      state.error = '';
      renderNavStatus();
      return;
    }
    const snap = await api('/sync');
    const firstLoad = !state.dashboard;
    state.dashboard = buildDashboard(snap.value);
    state.revision = snap.revision || rev;
    state.syncedAt = Date.now();
    state.error = '';
    if (firstLoad) {
      state.expandedGroups = new Set(state.dashboard.groups.map((g) => g.group.id));
    }
    renderDashboard();
  } catch (e) {
    if (e.status === 401) {
      stopPolling();
      state.user = null;
      state.dashboard = null;
      renderLogin('登录状态已过期，请重新登录');
      return;
    }
    state.error = e.message || '暂时无法获取云端资产';
    if (state.dashboard) renderDashboard();
    else renderLogin(state.error);
  } finally {
    state.busy = false;
    renderNavStatus();
  }
}

function startPolling() {
  stopPolling();
  state.pollTimer = setInterval(() => {
    if (!document.hidden && state.user && !state.busy) {
      fetchAssets({ silent: true }).catch(() => {});
    }
  }, 30000);
}

function stopPolling() {
  clearInterval(state.pollTimer);
  state.pollTimer = null;
}

/* --- Login View --- */

function renderLogin(errorMessage = '') {
  sheetEl.open && sheetEl.close();
  appEl.innerHTML = `
    <main class="auth-stage">
      <section class="auth-card" aria-label="登录日盈资产看板">
        <div class="auth-head">
          <div class="auth-logo"><img src="/icon.svg" alt="日盈"></div>
          <h1>日盈 · 资产看板</h1>
          <p>登录你的日盈同步账号，随时清晰查看净资产与账户分布</p>
        </div>
        <form id="login-form" novalidate>
          <label class="field">
            <span>账号</span>
            <input name="username" type="text" autocomplete="username" maxlength="32" required autofocus placeholder="输入日盈账号">
          </label>
          <label class="field">
            <span>密码</span>
            <input name="password" type="password" autocomplete="current-password" maxlength="256" required placeholder="输入密码">
          </label>
          <p class="auth-error" id="login-error" role="alert">${esc(errorMessage)}</p>
          <button class="btn-primary auth-submit" type="submit">登录查看资产</button>
        </form>
        <p class="auth-foot">网页版仅提供只读资产看板，不会修改云端账本。<br>数据仅保存在页面内存中，关闭标签页自动清除。</p>
      </section>
    </main>
  `;

  $('#login-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const form = e.currentTarget;
    const btn = form.querySelector('button[type="submit"]');
    const errEl = $('#login-error');
    const fd = new FormData(form);
    const username = String(fd.get('username') || '').trim();
    const password = String(fd.get('password') || '');
    if (!username || !password) {
      errEl.textContent = '请输入账号和密码';
      return;
    }
    btn.disabled = true;
    btn.textContent = '正在登录…';
    errEl.textContent = '';
    try {
      const { value } = await api('/login', {
        method: 'POST',
        body: JSON.stringify({ username, password }),
      });
      state.user = value.user;
      state.dashboard = null;
      state.revision = 0;
      await fetchAssets({ force: true });
      startPolling();
    } catch (err) {
      errEl.textContent = err.status === 401 ? '账号或密码不正确' : (err.message || '登录失败');
      btn.disabled = false;
      btn.textContent = '登录查看资产';
    }
  });
}

/* --- Dashboard View --- */

function syncStatusText() {
  if (state.busy) return '正在刷新云端资产…';
  if (state.error) return '同步受阻 · 点击刷新重试';
  if (!state.syncedAt) return '准备就绪';
  const t = new Date(state.syncedAt).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' });
  return `云端只读 · ${t} 更新`;
}

function renderNavStatus() {
  const el = $('#nav-status');
  if (!el) return;
  const dotCls = state.busy ? 'busy' : state.error ? 'error' : '';
  el.innerHTML = `<span class="status-dot ${dotCls}"></span><span>${esc(state.user?.username || '')} · ${esc(syncStatusText())}</span>`;
}

function themeLabel() {
  return state.theme === 'dark' ? '深色' : state.theme === 'light' ? '浅色' : '自动';
}

function themeIcon() {
  return state.theme === 'dark' ? ICONS.moon : state.theme === 'light' ? ICONS.sun : ICONS.auto;
}

function gcIndex(colorIndex) {
  return ((colorIndex % 8) + 8) % 8;
}

function renderProgressBarSvg(segments) {
  let x = 0;
  const rects = [];
  for (const seg of segments) {
    const w = Math.max(0, Math.min(100 - x, seg.pct));
    if (w > 0) {
      rects.push(`<rect class="${seg.cls}" x="${x.toFixed(2)}" y="0" width="${w.toFixed(2)}" height="5" rx="2.5"/>`);
      x += w + 0.8;
    }
  }
  return `<svg class="bar-svg" viewBox="0 0 100 5" preserveAspectRatio="none" aria-hidden="true">${rects.join('')}</svg>`;
}

function renderHero(d) {
  const { totals, liquidity, investmentSummary, lastSnapshot, changeSinceLast, goal } = d;
  const lastText = lastSnapshot
    ? `上次盘点 · ${formatRelativeDay(lastSnapshot.snapshot.at)}（${formatDateYMD(lastSnapshot.snapshot.at)}）`
    : '还没有盘点记录';

  const changePill = changeSinceLast != null ? `
    <button type="button" class="aurora-change-pill" data-action="movements">
      <span class="pill-muted">较上次盘点</span>
      <span class="num ${signClass(changeSinceLast)}">${changeSinceLast === 0 ? '0.00' : money(changeSinceLast, { signed: true })}</span>
      ${ICONS.chevRight}
    </button>
  ` : '';

  const liqTotal = liquidity.total;
  const cashPct = state.hidden || liqTotal <= 0 ? 0 : Math.max(0, (liquidity.cash / liqTotal) * 100);
  const lockPct = state.hidden || liqTotal <= 0 ? 0 : Math.max(0, (liquidity.locked / liqTotal) * 100);
  const invPct = state.hidden || liqTotal <= 0 ? 0 : Math.max(0, (liquidity.invested / liqTotal) * 100);

  const rightTile = goal ? `
    <div class="aurora-tile">
      <div class="aurora-tile-head">
        <span>攒钱目标 · ¥${esc(compact(goal.target))}</span>
        <span class="num">${state.hidden ? '••••' : (goal.reached ? '已达成' : `${(goal.fraction * 100).toFixed(1)}%`)}</span>
      </div>
      <div class="aurora-tile-val num">${goal.reached ? '目标已达成' : `还差 ¥${money(goal.remaining)}`}</div>
      <div class="aurora-bar">
        ${renderProgressBarSvg([{ pct: state.hidden ? 0 : goal.fraction * 100, cls: 'seg-goal' }])}
      </div>
      <div class="aurora-tile-foot">
        <span>${goal.reached ? '继续保持稳健积累' : (goal.monthsToGo ? `按近期节奏约 ${formatMonths(goal.monthsToGo)}` : '持续盘点后估算达成时间')}</span>
      </div>
    </div>
  ` : `
    <div class="aurora-tile">
      <div class="aurora-tile-head">
        <span>资产构成</span>
        <span class="num">${d.activeAccountsCount} 个活跃账户</span>
      </div>
      <div class="aurora-tile-val num">投资 ¥${money(liquidity.invested)}</div>
      <div class="aurora-bar">
        ${renderProgressBarSvg([{ pct: invPct, cls: 'seg-goal' }])}
      </div>
      <div class="aurora-tile-foot">
        <span>投资占总资产 ${state.hidden ? '••••' : formatPercent(liquidity.invested, liqTotal)}</span>
        <span>锁定 ¥${money(liquidity.locked)}</span>
      </div>
    </div>
  `;

  return `
    <section class="aurora-hero" aria-label="净资产总览">
      <div class="aurora-top">
        <div>
          <div class="aurora-label">净资产</div>
          <div class="aurora-sub">${esc(lastText)}</div>
        </div>
        ${changePill}
      </div>
      <div class="aurora-figure">
        <span class="aurora-currency">¥</span>
        <span class="aurora-amount num">${money(totals.netWorth)}</span>
      </div>
      <div class="aurora-metrics">
        <div>
          <div class="aurora-stat-label">总资产</div>
          <div class="aurora-stat-value num">¥${money(totals.assets)}</div>
        </div>
        <div>
          <div class="aurora-stat-label">总负债${totals.assets > 0 ? ` · ${state.hidden ? '••••' : formatPercent(totals.debtDisplay, totals.assets)}` : ''}</div>
          <div class="aurora-stat-value num">¥${money(totals.debtDisplay)}</div>
        </div>
        <div>
          <div class="aurora-stat-label">${investmentSummary.hasInvestmentAccounts ? '投资累计盈亏' : '盘点次数'}</div>
          <div class="aurora-stat-value num ${investmentSummary.hasInvestmentAccounts ? signClass(investmentSummary.totalPnl) : ''}">
            ${investmentSummary.hasInvestmentAccounts ? money(investmentSummary.totalPnl, { signed: true }) : `${d.history.length} 次`}
          </div>
        </div>
      </div>
      <div class="aurora-tiles">
        <div class="aurora-tile">
          <div class="aurora-tile-head">
            <span>可用现金</span>
            <span class="num">占 ${state.hidden ? '••••' : formatPercent(liquidity.cash, liqTotal)}</span>
          </div>
          <div class="aurora-tile-val num">¥${money(liquidity.cash)}</div>
          <div class="aurora-bar">
            ${renderProgressBarSvg([
              { pct: cashPct, cls: 'seg-cash' },
              { pct: lockPct, cls: 'seg-locked' },
              { pct: invPct, cls: 'seg-invest' },
            ])}
          </div>
          <div class="aurora-tile-foot">
            <span>随时可动用</span>
            <span>锁定 ¥${money(liquidity.locked)}</span>
          </div>
        </div>
        ${rightTile}
      </div>
    </section>
  `;
}

function metricValue(point, metric) {
  if (metric === 'assets') return point.assets;
  if (metric === 'liabilities') return point.liabilities;
  return point.netWorth;
}

function buildSmoothPath(coords) {
  if (coords.length === 1) return `M ${coords[0].x} ${coords[0].y}`;
  if (coords.length === 2) return `M ${coords[0].x} ${coords[0].y} L ${coords[1].x} ${coords[1].y}`;
  let d = `M ${coords[0].x.toFixed(1)} ${coords[0].y.toFixed(1)}`;
  for (let i = 0; i < coords.length - 1; i += 1) {
    const p0 = coords[Math.max(0, i - 1)];
    const p1 = coords[i];
    const p2 = coords[i + 1];
    const p3 = coords[Math.min(coords.length - 1, i + 2)];
    const c1x = p1.x + (p2.x - p0.x) / 6;
    const c1y = p1.y + (p2.y - p0.y) / 6;
    const c2x = p2.x - (p3.x - p1.x) / 6;
    const c2y = p2.y - (p3.y - p1.y) / 6;
    d += ` C ${c1x.toFixed(1)} ${c1y.toFixed(1)}, ${c2x.toFixed(1)} ${c2y.toFixed(1)}, ${p2.x.toFixed(1)} ${p2.y.toFixed(1)}`;
  }
  return d;
}

function renderTrendCard(d) {
  const points = filterHistoryByRange(d.history, state.range);
  const ranges = [['3m', '3 个月'], ['6m', '半年'], ['1y', '1 年'], ['all', '全部']];
  const metrics = [['netWorth', '净资产'], ['assets', '总资产'], ['liabilities', '总负债']];

  let body = '';
  if (!points.length) {
    body = `<div class="empty-state"><h3>还没有盘点曲线</h3>在手机端完成资产盘点后，这里会呈现你的净资产变化走势。</div>`;
  } else {
    const vals = points.map((p) => metricValue(p, state.metric));
    const min = Math.min(...vals);
    const max = Math.max(...vals);
    const pad = (max - min) * 0.12 || Math.max(Math.abs(max) * 0.1, 100);
    const lo = min - pad;
    const hi = max + pad;
    const span = hi - lo || 1;
    const W = 620;
    const H = 200;
    const left = 10;
    const right = W - 64;
    const top = 14;
    const bottom = H - 16;

    const coords = points.map((p, i) => {
      const x = points.length === 1 ? (left + right) / 2 : left + (i / (points.length - 1)) * (right - left);
      const y = bottom - ((vals[i] - lo) / span) * (bottom - top);
      return { x, y, point: p, val: vals[i] };
    });

    const linePath = buildSmoothPath(coords);
    const areaPath = `${linePath} L ${coords.at(-1).x.toFixed(1)} ${bottom} L ${coords[0].x.toFixed(1)} ${bottom} Z`;
    const gridTicks = [0, 0.5, 1].map((t) => ({
      y: top + t * (bottom - top),
      val: Math.round(hi - t * span),
    }));

    const latest = coords.at(-1);
    const first = coords[0];
    const rangeDiff = latest.val - first.val;
    const metricLabel = metrics.find(([k]) => k === state.metric)[1];

    body = `
      <div class="chart-controls">
        <div class="segmented" role="tablist" aria-label="走势维度">
          ${metrics.map(([k, label]) => `<button type="button" role="tab" aria-selected="${state.metric === k}" class="${state.metric === k ? 'active' : ''}" data-action="metric" data-metric="${k}">${label}</button>`).join('')}
        </div>
        <div class="segmented" role="tablist" aria-label="时间范围">
          ${ranges.map(([k, label]) => `<button type="button" role="tab" aria-selected="${state.range === k}" class="${state.range === k ? 'active' : ''}" data-action="range" data-range="${k}">${label}</button>`).join('')}
        </div>
      </div>
      <div class="chart-readout" id="trend-readout">
        <span class="chart-readout-val num">¥${money(latest.val)}</span>
        <span class="chart-readout-meta">
          <span>${esc(metricLabel)} · ${formatDateYMD(latest.point.snapshot.at)}</span>
          ${points.length > 1 ? `<span class="num ${signClass(rangeDiff)}">区间 ${money(rangeDiff, { signed: true })}</span>` : ''}
        </span>
      </div>
      <div class="chart-stage" id="trend-stage">
        <svg class="trend-svg" viewBox="0 0 ${W} ${H}" preserveAspectRatio="none" role="img" aria-label="${esc(`${metricLabel}走势，共 ${points.length} 次盘点`)}">
          <defs>
            <linearGradient id="trend-fill" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="var(--accent)" stop-opacity="0.22"/>
              <stop offset="100%" stop-color="var(--accent)" stop-opacity="0.0"/>
            </linearGradient>
          </defs>
          ${gridTicks.map((g) => `
            <line class="trend-grid" x1="${left}" y1="${g.y.toFixed(1)}" x2="${right}" y2="${g.y.toFixed(1)}"/>
            <text class="trend-axis-label" x="${W - 4}" y="${(g.y + 4).toFixed(1)}" text-anchor="end">${esc(compact(g.val))}</text>
          `).join('')}
          ${points.length > 1 ? `<path d="${areaPath}" fill="url(#trend-fill)"/>` : ''}
          <path class="trend-line" d="${linePath}"/>
          <line class="trend-cursor" id="trend-cursor" x1="0" y1="${top}" x2="0" y2="${bottom}" visibility="hidden"/>
          ${coords.map((c, idx) => `<circle class="trend-dot ${idx === coords.length - 1 ? 'active' : ''}" data-idx="${idx}" cx="${c.x.toFixed(1)}" cy="${c.y.toFixed(1)}" r="${idx === coords.length - 1 ? 4.5 : 3}"/>`).join('')}
        </svg>
        <div class="chart-footer num">
          <span>${formatDateShort(first.point.snapshot.at)}</span>
          <span>共 ${points.length} 次盘点 · 悬停可查看明细</span>
          <span>${formatDateShort(latest.point.snapshot.at)}</span>
        </div>
      </div>
    `;
  }

  return `
    <section class="card" aria-label="净资产走势">
      <div class="card-head">
        <div class="card-title-group">
          <h2>资产走势</h2>
          <span class="card-count">${points.length ? `最近盘点 ${formatDateShort(points.at(-1).snapshot.at)}` : ''}</span>
        </div>
      </div>
      ${body}
    </section>
  `;
}

function renderAllocationCard(d) {
  const { allocation, totals } = d;
  const dark = isDarkActive();
  if (!allocation.length) {
    return `
      <section class="card" aria-label="资产配置">
        <div class="card-head"><h2>资产配置</h2></div>
        <div class="empty-state">暂无正向资产分组可展示</div>
      </section>
    `;
  }

  const r = 74;
  const circ = 2 * Math.PI * r;
  let offset = 0;
  const gap = allocation.length > 1 ? 3 : 0;

  const segments = allocation.map((item, idx) => {
    const len = Math.max(0, item.share * circ - gap);
    const seg = {
      idx,
      item,
      color: groupColor(item.group.colorIndex, dark),
      dash: `${len.toFixed(2)} ${(circ - len).toFixed(2)}`,
      offset: (-offset).toFixed(2),
    };
    offset += item.share * circ;
    return seg;
  });

  return `
    <section class="card" aria-label="资产配置" id="alloc-card">
      <div class="card-head">
        <div class="card-title-group">
          <h2>资产配置</h2>
          <span class="card-count">${allocation.length} 个分组</span>
        </div>
      </div>
      <div class="alloc-wrap">
        <div class="donut-box">
          <svg class="donut-svg" viewBox="0 0 184 184" role="img" aria-label="资产配置环形图">
            ${segments.map((s) => `
              <circle
                class="donut-seg"
                data-alloc-idx="${s.idx}"
                cx="92" cy="92" r="${r}"
                stroke="${s.color}"
                stroke-dasharray="${s.dash}"
                stroke-dashoffset="${s.offset}"
              />
            `).join('')}
          </svg>
          <div class="donut-center" id="donut-center">
            <span class="donut-center-label">总资产</span>
            <span class="donut-center-value num">¥${compact(totals.assets)}</span>
            <span class="donut-center-share">100%</span>
          </div>
        </div>
        <div class="alloc-list">
          ${segments.map((s) => {
            const ci = gcIndex(s.item.group.colorIndex);
            return `
            <div class="alloc-item gc-${ci}" data-alloc-idx="${s.idx}" tabindex="0">
              <div class="alloc-row">
                <span class="alloc-name">
                  <span class="color-dot"></span>
                  <span>${esc(s.item.group.name)}</span>
                </span>
                <span class="alloc-val num">
                  <span>¥${money(s.item.value)}</span>
                  <span class="alloc-pct">${state.hidden ? '••••' : `${(s.item.share * 100).toFixed(1)}%`}</span>
                </span>
              </div>
              <div class="alloc-track">
                ${renderProgressBarSvg([{ pct: s.item.share * 100, cls: 'alloc-fill-rect' }])}
              </div>
            </div>
          `;
          }).join('')}
        </div>
      </div>
    </section>
  `;
}

function renderAccountsCard(d) {
  const q = state.query.trim().toLowerCase();
  const matches = (row) => {
    if (!q) return true;
    const text = [
      row.account.name,
      row.account.institution,
      row.account.purpose,
      row.account.code,
      row.group?.name,
    ].filter(Boolean).join(' ').toLowerCase();
    return text.includes(q);
  };

  const visibleGroups = d.groups
    .map((g) => ({ ...g, rows: g.rows.filter(matches) }))
    .filter((g) => g.rows.length > 0 || (!q && d.groups.length <= 8 && g.rows.length === 0));

  const visibleDisabled = d.disabledRows.filter(matches);

  const groupsHtml = visibleGroups.filter((g) => g.rows.length > 0).map((g) => {
    const ci = gcIndex(g.group.colorIndex);
    const isOpen = q ? true : state.expandedGroups.has(g.group.id);
    const initial = g.group.name.slice(0, 1) || '账';
    const subParts = [`${g.rows.length} 个账户`];
    if (g.group.isLiability) subParts.push('负债');
    else if (g.share > 0) subParts.push(`占 ${state.hidden ? '••••' : `${(g.share * 100).toFixed(1)}%`}`);

    return `
      <details class="group-block" data-group-id="${esc(g.group.id)}" ${isOpen ? 'open' : ''}>
        <summary class="group-summary">
          <div class="group-left">
            <span class="group-badge gc-${ci}">${esc(initial)}</span>
            <div>
              <div class="group-name">${esc(g.group.name)}</div>
              <div class="group-sub">${esc(subParts.join(' · '))}</div>
            </div>
          </div>
          <div class="group-right num">
            <span>¥${money(g.subtotal)}</span>
            ${ICONS.chevDown}
          </div>
        </summary>
        <div class="account-list">
          ${g.rows.map((r) => {
            const metaParts = [];
            if (r.account.institution) metaParts.push(r.account.institution);
            if (r.account.purpose) metaParts.push(r.account.purpose);
            if (r.account.cardTail) metaParts.push(`尾号 ${r.account.cardTail}`);
            if (r.account.code) metaParts.push(r.account.code);
            if (!metaParts.length) metaParts.push(r.isInvestment ? '投资账户' : (r.liability ? '负债账户' : '普通账户'));
            return `
              <button type="button" class="account-row" data-action="account" data-id="${esc(r.account.id)}">
                <div class="account-info">
                  <div class="account-name-line">
                    <span class="account-name">${esc(r.account.name)}</span>
                    ${r.lockDays ? `<span class="mini-tag lock">锁定 ${r.lockDays} 天</span>` : ''}
                    ${!r.counted ? '<span class="mini-tag">不计入净资产</span>' : ''}
                  </div>
                  <div class="account-meta">${esc(metaParts.join(' · '))}</div>
                </div>
                <div class="account-figures">
                  <div class="account-balance num">¥${money(r.display)}</div>
                  ${r.pnl != null ? `<div class="account-pnl num ${signClass(r.pnl)}">盈亏 ${money(r.pnl, { signed: true })}</div>` : ''}
                </div>
                ${ICONS.chevRight}
              </button>
            `;
          }).join('')}
        </div>
      </details>
    `;
  }).join('');

  const disabledHtml = visibleDisabled.length ? `
    <details class="group-block" ${q ? 'open' : ''}>
      <summary class="group-summary">
        <div class="group-left">
          <span class="group-badge group-badge-muted">停</span>
          <div>
            <div class="group-name">已停用账户</div>
            <div class="group-sub">${visibleDisabled.length} 个账户 · 不计入净资产</div>
          </div>
        </div>
        <div class="group-right">${ICONS.chevDown}</div>
      </summary>
      <div class="account-list">
        ${visibleDisabled.map((r) => `
          <button type="button" class="account-row" data-action="account" data-id="${esc(r.account.id)}">
            <div class="account-info">
              <div class="account-name-line"><span class="account-name">${esc(r.account.name)}</span></div>
              <div class="account-meta">${esc(r.group?.name || '已停用')}</div>
            </div>
            <div class="account-figures">
              <div class="account-balance num">¥${money(r.display)}</div>
            </div>
            ${ICONS.chevRight}
          </button>
        `).join('')}
      </div>
    </details>
  ` : '';

  const content = groupsHtml || disabledHtml
    ? groupsHtml + disabledHtml
    : `<div class="empty-state">${q ? '没有找到匹配的账户' : '当前账号下还没有资产账户，请在手机端日盈中建立账户并同步。'}</div>`;

  return `
    <section class="card" aria-label="我的账户">
      <div class="card-head">
        <div class="card-title-group">
          <h2>我的账户</h2>
          <span class="card-count">${d.activeAccountsCount} 个活跃账户</span>
        </div>
        ${d.activeAccountsCount > 0 ? `<button type="button" class="text-link" data-action="toggle-all">${state.allExpanded ? '全部收起' : '全部展开'}</button>` : ''}
      </div>
      ${d.activeAccountsCount > 0 ? `
        <div class="accounts-toolbar">
          <div class="search-box">
            ${ICONS.search}
            <input type="search" id="account-search" value="${esc(state.query)}" placeholder="搜索账户名、机构或用途…" aria-label="搜索账户">
          </div>
        </div>
      ` : ''}
      ${content}
    </section>
  `;
}

function renderSnapshotsCard(d) {
  const recent = [...d.history].reverse().slice(0, 8);
  return `
    <section class="card" aria-label="最近盘点">
      <div class="card-head">
        <div class="card-title-group">
          <h2>最近盘点</h2>
          <span class="card-count">${d.history.length ? `共 ${d.history.length} 次` : ''}</span>
        </div>
      </div>
      ${recent.length ? `
        <div class="snap-list">
          ${recent.map((item) => `
            <button type="button" class="snap-row" data-action="snapshot" data-id="${esc(item.snapshot.id)}">
              <div>
                <div class="snap-date num">${formatDateYMD(item.snapshot.at)}</div>
                <div class="snap-rel">${esc(formatRelativeDay(item.snapshot.at))}${item.snapshot.note ? ` · ${esc(item.snapshot.note)}` : ''}</div>
              </div>
              <div class="snap-right">
                <div class="snap-figures">
                  <div class="snap-total num">¥${money(item.netWorth)}</div>
                  ${item.delta != null ? `<div class="snap-delta num ${signClass(item.delta)}">${money(item.delta, { signed: true })}</div>` : ''}
                </div>
                ${ICONS.chevRight}
              </div>
            </button>
          `).join('')}
        </div>
      ` : `<div class="empty-state">还没有盘点记录</div>`}
    </section>
  `;
}

function renderDashboard() {
  const d = state.dashboard;
  if (!d) return;

  appEl.innerHTML = `
    <header class="nav-bar" id="nav-bar">
      <div class="nav-inner">
        <div class="nav-brand">
          <img src="/icon.svg" alt="日盈">
          <div>
            <div class="nav-title">日盈 · 资产看板</div>
            <div class="nav-meta" id="nav-status"></div>
          </div>
        </div>
        <div class="nav-controls">
          <button type="button" class="glass-chip ${state.hidden ? 'is-active' : ''}" data-action="privacy" aria-pressed="${state.hidden}" title="显示或隐藏金额">
            ${state.hidden ? ICONS.eyeOff : ICONS.eye}
            <span class="chip-label-hide-sm">${state.hidden ? '已隐藏' : '隐藏金额'}</span>
          </button>
          <button type="button" class="glass-chip" data-action="up-color" title="切换涨跌配色">
            <span>${state.upIsRed ? '红涨绿跌' : '绿涨红跌'}</span>
          </button>
          <button type="button" class="glass-chip" data-action="theme" title="切换浅色、深色或跟随系统">
            ${themeIcon()}
            <span class="chip-label-hide-sm">${themeLabel()}</span>
          </button>
          <button type="button" class="glass-chip icon-only" data-action="refresh" aria-label="刷新云端资产" title="刷新云端资产">
            ${ICONS.refresh}
          </button>
          <button type="button" class="glass-chip" data-action="logout" title="退出登录">
            ${ICONS.logout}
            <span class="chip-label-hide-sm">退出</span>
          </button>
        </div>
      </div>
    </header>
    <main class="dashboard">
      ${state.error ? `<div class="sync-error" role="alert"><span>${esc(state.error)}</span><button type="button" class="glass-chip" data-action="refresh">立即重试</button></div>` : ''}
      ${renderHero(d)}
      <div class="board-grid">
        <div class="board-col">
          ${renderTrendCard(d)}
          ${renderAccountsCard(d)}
        </div>
        <div class="board-col">
          ${renderAllocationCard(d)}
          ${renderSnapshotsCard(d)}
        </div>
      </div>
      <footer class="board-footer">日盈 Web 资产看板 · v1.5.6 · 只读模式，数据实时同步自你的日盈云端账本</footer>
    </main>
  `;

  renderNavStatus();
  syncNavScroll();
  bindInteractiveCharts(d);
  bindSearchAndDetails();
}

/* --- Interactive Charts & Details --- */

function bindInteractiveCharts(d) {
  // 1. Trend chart 1:1 pointer scrubbing
  const stage = $('#trend-stage');
  if (stage) {
    const points = filterHistoryByRange(d.history, state.range);
    const svg = stage.querySelector('svg');
    const cursor = $('#trend-cursor');
    const readout = $('#trend-readout');
    const dots = [...stage.querySelectorAll('.trend-dot')];
    const metricNames = { netWorth: '净资产', assets: '总资产', liabilities: '总负债' };

    const updateHover = (idx) => {
      if (idx < 0 || idx >= points.length) return;
      const p = points[idx];
      const val = metricValue(p, state.metric);
      dots.forEach((el, i) => {
        el.classList.toggle('active', i === idx);
        el.setAttribute('r', i === idx ? '5' : '3');
      });
      const cx = dots[idx]?.getAttribute('cx');
      if (cursor && cx) {
        cursor.setAttribute('x1', cx);
        cursor.setAttribute('x2', cx);
        cursor.setAttribute('visibility', 'visible');
      }
      if (readout) {
        const prev = idx > 0 ? metricValue(points[idx - 1], state.metric) : null;
        const delta = prev != null ? val - prev : null;
        readout.innerHTML = `
          <span class="chart-readout-val num">¥${money(val)}</span>
          <span class="chart-readout-meta">
            <span>${esc(metricNames[state.metric])} · ${formatDateYMD(p.snapshot.at)}</span>
            ${delta != null ? `<span class="num ${signClass(delta)}">较上次 ${money(delta, { signed: true })}</span>` : ''}
          </span>
        `;
      }
    };

    const pickIndex = (clientX) => {
      const rect = svg.getBoundingClientRect();
      const relX = ((clientX - rect.left) / rect.width) * 620;
      let best = 0;
      let bestDist = Infinity;
      dots.forEach((dot, i) => {
        const dist = Math.abs(Number(dot.getAttribute('cx')) - relX);
        if (dist < bestDist) {
          bestDist = dist;
          best = i;
        }
      });
      return best;
    };

    stage.addEventListener('pointermove', (e) => updateHover(pickIndex(e.clientX)));
    stage.addEventListener('pointerdown', (e) => updateHover(pickIndex(e.clientX)));
    stage.addEventListener('pointerleave', () => {
      if (cursor) cursor.setAttribute('visibility', 'hidden');
      updateHover(points.length - 1);
      if (cursor) cursor.setAttribute('visibility', 'hidden');
    });
  }

  // 2. Donut chart & legend bidirectional hover
  const allocCard = $('#alloc-card');
  if (allocCard && d.allocation.length) {
    const center = $('#donut-center');
    const segs = [...allocCard.querySelectorAll('.donut-seg')];
    const items = [...allocCard.querySelectorAll('.alloc-item')];

    const setHighlight = (idx) => {
      segs.forEach((el, i) => {
        el.classList.toggle('active', idx === i);
        el.classList.toggle('dimmed', idx != null && idx !== i);
      });
      items.forEach((el, i) => el.classList.toggle('active', idx === i));
      if (!center) return;
      if (idx == null) {
        center.innerHTML = `
          <span class="donut-center-label">总资产</span>
          <span class="donut-center-value num">¥${compact(d.totals.assets)}</span>
          <span class="donut-center-share">100%</span>
        `;
      } else {
        const it = d.allocation[idx];
        center.innerHTML = `
          <span class="donut-center-label">${esc(it.group.name)}</span>
          <span class="donut-center-value num">¥${compact(it.value)}</span>
          <span class="donut-center-share num">${state.hidden ? '••••' : `${(it.share * 100).toFixed(1)}%`}</span>
        `;
      }
    };

    const bind = (els) => els.forEach((el) => {
      const idx = Number(el.dataset.allocIdx);
      el.addEventListener('pointerenter', () => setHighlight(idx));
      el.addEventListener('focus', () => setHighlight(idx));
      el.addEventListener('pointerleave', () => setHighlight(null));
      el.addEventListener('blur', () => setHighlight(null));
    });
    bind(segs);
    bind(items);
  }
}

function bindSearchAndDetails() {
  const input = $('#account-search');
  if (input) {
    input.addEventListener('input', (e) => {
      state.query = e.target.value;
      const pos = e.target.selectionStart;
      renderDashboard();
      const next = $('#account-search');
      if (next) {
        next.focus();
        if (pos != null) next.setSelectionRange(pos, pos);
      }
    });
  }
  document.querySelectorAll('details[data-group-id]').forEach((det) => {
    det.addEventListener('toggle', () => {
      if (state.query.trim()) return;
      const id = det.dataset.groupId;
      if (det.open) state.expandedGroups.add(id);
      else state.expandedGroups.delete(id);
    });
  });
}

/* --- Read-only Detail Dialogs --- */

function openSheet(title, subtitle, bodyHtml) {
  sheetEl.innerHTML = `
    <div class="dialog-inner">
      <div class="dialog-head">
        <div>
          <h3>${esc(title)}</h3>
          ${subtitle ? `<div class="dialog-sub">${esc(subtitle)}</div>` : ''}
        </div>
        <button type="button" class="glass-chip icon-only" data-action="close-sheet" aria-label="关闭">${ICONS.close}</button>
      </div>
      <div class="dialog-body">${bodyHtml}</div>
    </div>
  `;
  if (!sheetEl.open) sheetEl.showModal();
}

function openAccountSheet(accountId) {
  const detail = buildAccountDetail(state.dashboard, accountId);
  if (!detail) return;
  const subParts = [detail.group?.name || '账户'];
  if (detail.account.institution) subParts.push(detail.account.institution);
  if (detail.account.purpose) subParts.push(detail.account.purpose);
  if (detail.account.cardTail) subParts.push(`尾号 ${detail.account.cardTail}`);

  let chartHtml = '';
  if (detail.series.length >= 2) {
    const vals = detail.series.map((p) => p.value);
    const min = Math.min(...vals);
    const max = Math.max(...vals);
    const span = max - min || 1;
    const coords = detail.series.map((p, i) => ({
      x: 8 + (i / (detail.series.length - 1)) * 464,
      y: 96 - ((p.value - min) / span) * 80,
    }));
    const line = buildSmoothPath(coords);
    const area = `${line} L ${coords.at(-1).x.toFixed(1)} 104 L ${coords[0].x.toFixed(1)} 104 Z`;
    chartHtml = `
      <div class="mini-chart-card">
        <div class="dialog-section-title">余额变化曲线（${formatDateShort(detail.series[0].at)} — ${formatDateShort(detail.series.at(-1).at)}）</div>
        <svg class="mini-chart-svg" viewBox="0 0 480 110" preserveAspectRatio="none">
          <defs>
            <linearGradient id="mini-fill" x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stop-color="var(--accent)" stop-opacity="0.22"/>
              <stop offset="100%" stop-color="var(--accent)" stop-opacity="0"/>
            </linearGradient>
          </defs>
          <path d="${area}" fill="url(#mini-fill)"/>
          <path class="trend-line" d="${line}"/>
        </svg>
      </div>
    `;
  }

  const statsHtml = detail.isInvestment ? `
    <div class="dialog-stats">
      <div class="dialog-stat">
        <div class="dialog-stat-label">净投入</div>
        <div class="dialog-stat-val num">¥${money(detail.netInvested)}</div>
      </div>
      <div class="dialog-stat">
        <div class="dialog-stat-label">累计盈亏</div>
        <div class="dialog-stat-val num ${signClass(detail.pnl)}">${money(detail.pnl, { signed: true })}</div>
      </div>
    </div>
  ` : '';

  const valsHtml = detail.recentValuations.length ? `
    <div>
      <h4 class="dialog-section-title">最近估值与盘点</h4>
      <div class="detail-list">
        ${detail.recentValuations.slice(0, 10).map((v) => `
          <div class="detail-row">
            <div>
              <div class="num">${formatDateYMD(v.at)}</div>
              <div class="detail-row-sub">${esc(v.note || (v.isBaseline ? '期初余额' : (v.snapshotId ? '资产盘点' : '更新余额')))}</div>
            </div>
            <div class="num"><strong>¥${money(v.display)}</strong></div>
          </div>
        `).join('')}
      </div>
    </div>
  ` : '';

  const flowsHtml = detail.recentFlows.length ? `
    <div>
      <h4 class="dialog-section-title">最近流水</h4>
      <div class="detail-list">
        ${detail.recentFlows.slice(0, 10).map((f) => `
          <div class="detail-row">
            <div>
              <div>${esc(f.note || f.kindLabel)}</div>
              <div class="detail-row-sub">${formatDateYMD(f.at)} · ${esc(f.fromName)} → ${esc(f.toName)}</div>
            </div>
            <div class="num ${signClass(detail.liability ? -f.delta : f.delta)}"><strong>${money(detail.liability ? -f.delta : f.delta, { signed: true })}</strong></div>
          </div>
        `).join('')}
      </div>
    </div>
  ` : '';

  openSheet(
    detail.account.name,
    subParts.join(' · '),
    `
      <div>
        <div class="dialog-stat-label">${detail.liability ? '当前欠款' : (detail.isInvestment ? '当前市值' : '当前余额')}</div>
        <div class="dialog-hero-val num">¥${money(detail.display)}</div>
      </div>
      ${statsHtml}
      ${chartHtml}
      ${valsHtml}
      ${flowsHtml}
    `,
  );
}

function openSnapshotSheet(snapshotId) {
  const item = state.dashboard.history.find((h) => h.snapshot.id === snapshotId);
  if (!item) return;
  openSheet(
    `盘点快照 · ${formatDateYMD(item.snapshot.at)}`,
    item.snapshot.note || `${formatRelativeDay(item.snapshot.at)} · 共 ${item.details.length} 个账户`,
    `
      <div class="dialog-stats">
        <div class="dialog-stat">
          <div class="dialog-stat-label">当日净资产</div>
          <div class="dialog-stat-val num">¥${money(item.netWorth)}</div>
        </div>
        <div class="dialog-stat">
          <div class="dialog-stat-label">总资产 / 总负债</div>
          <div class="dialog-stat-val num">¥${compact(item.assets)} / ¥${compact(item.liabilities)}</div>
        </div>
      </div>
      <div>
        <h4 class="dialog-section-title">账户估值明细</h4>
        <div class="detail-list">
          ${item.details.map((row) => `
            <div class="detail-row">
              <div>
                <div>${esc(row.account.name)}</div>
                <div class="detail-row-sub">${esc(row.group?.name || '')}${row.included ? '' : ' · 未计入净资产'}</div>
              </div>
              <div class="num"><strong>¥${money(row.display)}</strong></div>
            </div>
          `).join('')}
        </div>
      </div>
    `,
  );
}

function openMovementsSheet() {
  const d = state.dashboard;
  if (!d?.lastSnapshot) return;
  const rows = d.movementsSinceLast;
  openSheet(
    '盘点后账户变化',
    `自 ${formatDateYMD(d.lastSnapshot.snapshot.at)} 盘点以来 · 净变化 ${money(d.changeSinceLast, { signed: true })}`,
    rows.length ? `
      <div class="detail-list">
        ${rows.map((m) => `
          <div class="detail-row">
            <div>
              <div>${esc(m.account.name)}</div>
              <div class="detail-row-sub num">¥${money(m.startDisplay)} → ¥${money(m.endDisplay)}</div>
            </div>
            <div class="num ${signClass(m.change)}"><strong>${money(m.change, { signed: true })}</strong></div>
          </div>
        `).join('')}
      </div>
    ` : `<div class="empty-state">自上次盘点以来，计入净资产的账户余额尚未发生变化。</div>`,
  );
}

/* --- Global Event Handling --- */

function syncNavScroll() {
  const bar = $('#nav-bar');
  if (bar) bar.classList.toggle('scrolled', window.scrollY > 8);
}

window.addEventListener('scroll', syncNavScroll, { passive: true });

sheetEl.addEventListener('click', (e) => {
  if (e.target === sheetEl) sheetEl.close();
});

document.addEventListener('click', async (e) => {
  const btn = e.target.closest('[data-action]');
  if (!btn) return;
  const action = btn.dataset.action;

  switch (action) {
    case 'close-sheet':
      sheetEl.close();
      break;
    case 'privacy':
      state.hidden = !state.hidden;
      localStorage.setItem('gain-dash-hidden', state.hidden ? '1' : '0');
      renderDashboard();
      break;
    case 'up-color':
      state.upIsRed = !state.upIsRed;
      localStorage.setItem('gain-dash-up-red', state.upIsRed ? '1' : '0');
      applyAppearance();
      renderDashboard();
      break;
    case 'theme': {
      const order = ['system', 'light', 'dark'];
      state.theme = order[(order.indexOf(state.theme) + 1) % order.length];
      localStorage.setItem('gain-dash-theme', state.theme);
      applyAppearance();
      renderDashboard();
      break;
    }
    case 'refresh':
      await fetchAssets({ force: true });
      if (!state.error) showToast('已同步最新云端资产');
      break;
    case 'logout':
      try {
        await api('/logout', { method: 'POST', body: '{}' });
      } catch { /* clear client state regardless */ }
      stopPolling();
      state.user = null;
      state.dashboard = null;
      state.revision = 0;
      renderLogin();
      showToast('已退出登录');
      break;
    case 'range':
      state.range = btn.dataset.range;
      renderDashboard();
      break;
    case 'metric':
      state.metric = btn.dataset.metric;
      renderDashboard();
      break;
    case 'toggle-all':
      state.allExpanded = !state.allExpanded;
      if (state.allExpanded) {
        state.expandedGroups = new Set(state.dashboard.groups.map((g) => g.group.id));
      } else {
        state.expandedGroups.clear();
      }
      renderDashboard();
      break;
    case 'account':
      openAccountSheet(btn.dataset.id);
      break;
    case 'snapshot':
      openSnapshotSheet(btn.dataset.id);
      break;
    case 'movements':
      openMovementsSheet();
      break;
  }
});

/* --- Bootstrap --- */

api('/session')
  .then(async ({ value }) => {
    state.user = value.user;
    await fetchAssets({ force: true });
    startPolling();
  })
  .catch((e) => {
    renderLogin(e.status === 401 ? '' : (e.message || ''));
  });
