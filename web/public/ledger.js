/**
 * Pure read-only ledger calculation engine for the Gain Asset Dashboard.
 * Every formula matches Android's `com.assetboard.domain` (`Ledger`, `LedgerData`,
 * `NetWorthTrend`, `GoalProgress`, `Bills`, `Money`, `Dates`) cent-for-cent:
 *   - balance(t) = latest valuation with at <= t, plus flows strictly after it and at <= t.
 *   - netInvested(t) = (baselineCost ?? baselineValue) + contributions of flows in (baselineAt, t].
 *   - liabilities are stored as negative cents and displayed as positive debt amounts.
 */

const DAY_MS = 86400000;

const GROUP_COLORS_LIGHT = [
  '#2E7D67', '#5478AE', '#B8893A', '#BE6652',
  '#8470B3', '#3E8E9E', '#AE6485', '#788A4A',
];

const GROUP_COLORS_DARK = [
  '#6CC9B0', '#8FACE6', '#EBC06A', '#E8907E',
  '#B7A0E2', '#74CBDA', '#E09FB9', '#B2BE80',
];

export const CURRENCIES = [
  { code: 'CNY', label: '人民币', symbol: '\u00A5' },
  { code: 'USD', label: '美元', symbol: '$' },
  { code: 'JPY', label: '日元', symbol: 'JP\u00A5' },
  { code: 'EUR', label: '欧元', symbol: '\u20AC' },
  { code: 'HKD', label: '港币', symbol: 'HK$' },
  { code: 'GBP', label: '英镑', symbol: '\u00A3' },
];

export function resolveCurrency(code) {
  if (typeof code === 'string') {
    const upper = code.trim().toUpperCase();
    const hit = CURRENCIES.find((c) => c.code === upper);
    if (hit) return hit;
  }
  return CURRENCIES[0];
}

const FLOW_KINDS = {
  EXPENSE: '支出',
  INCOME: '收入',
  BUY: '申购',
  SELL: '赎回',
  DIVIDEND: '分红',
  TRANSFER: '转账',
  REPAY: '还款',
  BORROW: '借款',
  EXTERNAL_IN: '外部转入',
  EXTERNAL_OUT: '外部转出',
};

export const BUILTIN_EXPENSE_CATEGORIES = {
  food: '餐饮',
  transport: '交通',
  shopping: '购物',
  daily: '日用',
  housing: '居住',
  fun: '娱乐',
  health: '医疗',
  learning: '学习',
  social: '人情',
  other: '其他',
};

export const BUILTIN_INCOME_CATEGORIES = {
  salary: '工资',
  bonus: '奖金',
  parttime: '兼职',
  invest: '理财',
  gift: '红包',
  reimburse: '报销',
  refund: '退款',
  other_in: '其他',
};

export const COMPARE_PERIODS = [
  { key: 'yesterday', periodLabel: '较昨日', shortLabel: '昨日' },
  { key: 'week', periodLabel: '较上周', shortLabel: '上周' },
  { key: 'month', periodLabel: '较上月', shortLabel: '上月' },
  { key: 'quarter', periodLabel: '较近3月', shortLabel: '近3月' },
  { key: 'year', periodLabel: '较近1年', shortLabel: '近1年' },
  { key: 'all', periodLabel: '较首次', shortLabel: '首次' },
];

function normalizeSnapshot(raw) {
  if (raw && raw._normalized === true) return raw;
  const src = raw && typeof raw === 'object' ? raw : {};
  const currencyCode = typeof src.currencyCode === 'string' && src.currencyCode.trim()
    ? src.currencyCode.trim().toUpperCase()
    : 'CNY';
  return {
    _normalized: true,
    currencyCode,
    billCategories: Array.isArray(src.billCategories) ? src.billCategories : [],
    groups: Array.isArray(src.groups) ? src.groups : [],
    accounts: Array.isArray(src.accounts) ? src.accounts : [],
    valuations: Array.isArray(src.valuations) ? src.valuations : [],
    flows: Array.isArray(src.flows) ? src.flows : [],
    snapshots: Array.isArray(src.snapshots) ? src.snapshots : [],
    snapshotItems: Array.isArray(src.snapshotItems) ? src.snapshotItems : [],
    netWorthGoal: typeof src.netWorthGoal === 'number' && Number.isFinite(src.netWorthGoal)
      ? src.netWorthGoal : null,
  };
}

/** Local calendar date helpers immune to intraday hour offsets and DST shifts. */
function toLocalDateParts(ms) {
  const d = new Date(ms);
  const y = d.getFullYear();
  const m = d.getMonth() + 1;
  const day = d.getDate();
  return {
    y,
    m,
    d: day,
    dayNum: Math.floor(Date.UTC(y, m - 1, day) / DAY_MS),
    ymd: `${y}-${String(m).padStart(2, '0')}-${String(day).padStart(2, '0')}`,
  };
}

function daysInYearMonth(y, m) {
  return new Date(Date.UTC(y, m, 0)).getUTCDate();
}

function minusLocalDays(ld, days) {
  const dt = new Date(Date.UTC(ld.y, ld.m - 1, ld.d - days));
  const y = dt.getUTCFullYear();
  const m = dt.getUTCMonth() + 1;
  const d = dt.getUTCDate();
  return { y, m, d, dayNum: Math.floor(dt.getTime() / DAY_MS) };
}

function minusLocalMonths(ld, months) {
  const total = ld.y * 12 + (ld.m - 1) - months;
  const y = Math.floor(total / 12);
  const m0 = ((total % 12) + 12) % 12;
  const m = m0 + 1;
  const d = Math.min(ld.d, daysInYearMonth(y, m));
  return { y, m, d, dayNum: Math.floor(Date.UTC(y, m - 1, d) / DAY_MS) };
}

export function daysBetweenLocal(fromMs, toMs) {
  return toLocalDateParts(toMs).dayNum - toLocalDateParts(fromMs).dayNum;
}

/** Resolve bill category label matching Android's Bills.kt + optional custom billCategories. */
export function resolveBillCategoryLabel(categoryKey, isIncome = false, customCategories = []) {
  if (typeof categoryKey !== 'string' || !categoryKey.trim()) return null;
  const key = categoryKey.trim();
  if (Array.isArray(customCategories) && customCategories.length) {
    const exactDir = customCategories.find((c) => {
      if (!c || (c.key ?? c.id) !== key) return false;
      if (typeof c.income === 'boolean') return c.income === isIncome;
      if (typeof c.isIncome === 'boolean') return c.isIncome === isIncome;
      if (typeof c.kind === 'string') return (c.kind === 'INCOME') === isIncome;
      return true;
    });
    const anyDir = exactDir || customCategories.find((c) => c && (c.key ?? c.id) === key);
    const customLabel = anyDir?.label ?? anyDir?.name;
    if (typeof customLabel === 'string' && customLabel.trim()) return customLabel.trim();
  }
  const primary = isIncome ? BUILTIN_INCOME_CATEGORIES : BUILTIN_EXPENSE_CATEGORIES;
  const secondary = isIncome ? BUILTIN_EXPENSE_CATEGORIES : BUILTIN_INCOME_CATEGORIES;
  return primary[key] || secondary[key] || '其他';
}

export function formatFlowKindLabel(flow, customCategories = []) {
  const baseLabel = FLOW_KINDS[flow.kind] || flow.kind;
  const isIncome = flow.kind === 'INCOME';
  const catLabel = flow.category
    ? resolveBillCategoryLabel(flow.category, isIncome, customCategories)
    : null;
  const offsetLabel = flow.offsetCategory
    ? resolveBillCategoryLabel(flow.offsetCategory, false, customCategories)
    : null;

  if (offsetLabel) {
    return `${catLabel || (isIncome ? '退款' : baseLabel)} · 冲销${offsetLabel}`;
  }
  if (catLabel) {
    return `${baseLabel} · ${catLabel}`;
  }
  return baseLabel;
}

/** Change in account balance caused by a flow. */
function flowDelta(flow, accountId) {
  let d = 0;
  if (flow.toAccountId === accountId) d += (flow.amount || 0) - (flow.fee || 0);
  if (flow.fromAccountId === accountId) d -= (flow.amount || 0);
  return d;
}

/** Change in net invested capital caused by a flow. */
function flowContribution(flow, accountId) {
  let c = 0;
  if (flow.toAccountId === accountId) {
    c += (flow.amount || 0) - (flow.fee || 0);
    if (flow.feeOn === 'TO') c += (flow.fee || 0);
  }
  if (flow.fromAccountId === accountId) {
    c -= (flow.amount || 0);
    if (flow.feeOn === 'FROM') c += (flow.fee || 0);
  }
  return c;
}

function involves(flow, accountId) {
  return flow.fromAccountId === accountId || flow.toAccountId === accountId;
}

export function balanceAt(data, accountId, at = Number.MAX_SAFE_INTEGER) {
  let anchor = null;
  for (const v of data.valuations) {
    if (v.accountId === accountId && v.at <= at) {
      if (!anchor || v.at > anchor.at) anchor = v;
    }
  }
  if (!anchor) return null;
  let sum = anchor.value;
  for (const f of data.flows) {
    if (involves(f, accountId) && f.at > anchor.at && f.at <= at) {
      sum += flowDelta(f, accountId);
    }
  }
  return sum;
}

export function netInvestedAt(data, account, at = Number.MAX_SAFE_INTEGER) {
  if (at < account.baselineAt) return null;
  let base = account.baselineCost;
  if (base == null) {
    const baselineVal = data.valuations.find(
      (v) => v.accountId === account.id && v.at === account.baselineAt,
    );
    if (!baselineVal) return null;
    base = baselineVal.value;
  }
  let sum = base;
  for (const f of data.flows) {
    if (involves(f, account.id) && f.at > account.baselineAt && f.at <= at) {
      sum += flowContribution(f, account.id);
    }
  }
  return sum;
}

function displayAmount(stored, isLiability) {
  if (stored == null) return null;
  return isLiability ? -stored : stored;
}

export function formatMoney(cents, { signed = false } = {}) {
  if (cents == null || !Number.isFinite(cents)) return '—';
  const sign = cents < 0 ? '-' : (signed && cents > 0 ? '+' : '');
  const abs = Math.abs(cents) / 100;
  return sign + abs.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

export function formatCompactMoney(cents) {
  if (cents == null || !Number.isFinite(cents)) return '—';
  const sign = cents < 0 ? '-' : '';
  const yuan = Math.abs(cents) / 100;
  if (yuan >= 1e8) return `${sign}${(yuan / 1e8).toFixed(2).replace(/\.?0+$/, '')}亿`;
  if (yuan >= 1e4) return `${sign}${(yuan / 1e4).toFixed(2).replace(/\.?0+$/, '')}万`;
  return sign + yuan.toLocaleString('zh-CN', { maximumFractionDigits: 0 });
}

export function formatPercent(part, total) {
  if (!total || total <= 0) return '0.0%';
  return `${((part / total) * 100).toFixed(1)}%`;
}

/** Formats a signed percentage ratio cleanly without "-0.0%", matching NetWorthTrend.formatRatio. */
export function formatSignedRatio(ratio, delta) {
  if (ratio == null || !Number.isFinite(ratio)) return null;
  if (delta === 0) return '0.0%';
  const absPct = Math.abs(ratio * 100);
  const sign = delta > 0 ? '+' : '-';
  if (absPct < 0.01) return `${sign}<0.01%`;
  if (absPct < 10) return `${sign}${absPct.toFixed(2)}%`;
  return `${sign}${absPct.toFixed(1)}%`;
}

export function groupColor(index, dark = false) {
  const palette = dark ? GROUP_COLORS_DARK : GROUP_COLORS_LIGHT;
  const i = ((index % palette.length) + palette.length) % palette.length;
  return palette[i];
}

/**
 * Map of accountId -> stored valuation cents included in a specific stocktake snapshot,
 * matching Android's `NetWorthTrend.includedAt`.
 */
export function includedAccountsAt(rawOrData, snapshotId) {
  const data = normalizeSnapshot(rawOrData);
  const valuationById = new Map(data.valuations.map((v) => [v.id, v]));
  const accountIds = new Set(data.accounts.map((a) => a.id));
  const included = new Map();
  for (const item of data.snapshotItems) {
    if (item.snapshotId !== snapshotId || !item.included) continue;
    if (!accountIds.has(item.accountId)) continue;
    const val = valuationById.get(item.valuationId);
    if (!val || typeof val.value !== 'number') continue;
    included.set(item.accountId, val.value);
  }
  return included;
}

/**
 * Exact reconciliation between a historical stocktake point and current counted accounts.
 * Captures newly created, disabled, and includeInTotal-toggled accounts so that
 * `sum(m.change) === currentNetWorth - anchorNetWorth` always holds cent-for-cent.
 */
export function compareWithSnapshot(rawOrData, anchorPoint, currentRows = null) {
  if (!anchorPoint) return null;
  const data = normalizeSnapshot(rawOrData);
  const groupById = new Map(data.groups.map((g) => [g.id, g]));
  const snapshot = anchorPoint.snapshot || anchorPoint;
  const startMap = includedAccountsAt(data, snapshot.id);

  const endMap = new Map();
  if (Array.isArray(currentRows)) {
    for (const r of currentRows) {
      if (r && r.counted && r.account) {
        endMap.set(r.account.id, r.stored);
      }
    }
  } else {
    for (const acc of data.accounts) {
      if (!acc.isDisabled && acc.includeInTotal) {
        endMap.set(acc.id, balanceAt(data, acc.id, Number.MAX_SAFE_INTEGER) ?? 0);
      }
    }
  }

  let anchorNetWorth = typeof anchorPoint.netWorth === 'number' ? anchorPoint.netWorth : 0;
  if (typeof anchorPoint.netWorth !== 'number') {
    for (const v of startMap.values()) anchorNetWorth += v;
  }
  let currentNetWorth = 0;
  for (const v of endMap.values()) currentNetWorth += v;

  const delta = currentNetWorth - anchorNetWorth;
  const ratio = anchorNetWorth > 0 ? delta / anchorNetWorth : null;
  const pct = ratio != null ? ratio * 100 : null;
  const pctFormatted = ratio != null ? formatSignedRatio(ratio, delta) : null;

  const movements = [];
  for (const account of data.accounts) {
    const hasStart = startMap.has(account.id);
    const hasEnd = endMap.has(account.id);
    if (!hasStart && !hasEnd) continue;
    const start = hasStart ? startMap.get(account.id) : null;
    const end = hasEnd ? endMap.get(account.id) : null;
    const change = (end ?? 0) - (start ?? 0);
    if (start === end || change === 0) continue;
    const group = groupById.get(account.groupId) || null;
    const liability = Boolean(group?.isLiability);
    movements.push({
      account,
      group,
      liability,
      start,
      end,
      startDisplay: start != null ? displayAmount(start, liability) : null,
      endDisplay: end != null ? displayAmount(end, liability) : null,
      status: !hasStart ? 'added' : (!hasEnd ? 'removed' : 'changed'),
      change,
    });
  }

  movements.sort(
    (a, b) => Math.abs(b.change) - Math.abs(a.change)
      || ((a.account.sortOrder ?? 0) - (b.account.sortOrder ?? 0)),
  );

  return {
    anchorPoint,
    anchorSnapshot: snapshot,
    anchorNetWorth,
    currentNetWorth,
    delta,
    ratio,
    pct,
    pctFormatted,
    movements,
  };
}

/**
 * Prior-day closing multi-period comparisons ('yesterday' | 'week' | 'month' | 'quarter' | 'year' | 'all').
 * - Skips same-day stocktakes and takes each prior calendar day's closing stocktake.
 * - Bounds each horizon to its own calendar band so old snapshots (e.g. 14 months ago) are never
 *   mislabeled as "较上周" and instead land in their true horizon ('year' / 'all').
 * - Marks `exact = false` (label "较 YYYY-MM-DD") when an anchor deviates beyond the period's tight tolerance.
 */
export function buildComparisons(rawOrData, history, activeRows, now = Date.now()) {
  if (!Array.isArray(history) || !history.length) return [];
  const data = normalizeSnapshot(rawOrData);
  const today = toLocalDateParts(now);

  // Group prior-day snapshots by local calendar day and keep each day's closing (latest) point
  const byDay = new Map();
  for (const point of history) {
    const ld = toLocalDateParts(point.snapshot.at);
    if (ld.dayNum < today.dayNum) {
      byDay.set(ld.dayNum, { point, ld });
    }
  }
  const priorDays = [...byDay.values()].sort((a, b) => a.point.snapshot.at - b.point.snapshot.at);
  if (!priorDays.length) return [];

  const yesterdayTarget = minusLocalDays(today, 1);
  const weekCutoff = minusLocalDays(today, 7);
  const weekExactFloor = minusLocalDays(today, 14);
  const monthCutoff = minusLocalMonths(today, 1);
  const monthExactFloor = minusLocalMonths(today, 2);
  const quarterCutoff = minusLocalMonths(today, 3);
  const quarterExactFloor = minusLocalMonths(today, 6);
  const yearCutoff = minusLocalMonths(today, 12);
  const yearExactFloor = minusLocalMonths(today, 18);
  const yearMaxFloor = minusLocalMonths(today, 24);

  const findLatestInBand = (upperInclusive, lowerExclusive) => {
    for (let i = priorDays.length - 1; i >= 0; i -= 1) {
      const d = priorDays[i].ld.dayNum;
      if (d <= upperInclusive && d > lowerExclusive) return priorDays[i];
    }
    return null;
  };

  const usedSnapshotIds = new Set();
  const result = [];

  const pushPeriod = (meta, entry, exact) => {
    if (!entry) return;
    const snapId = entry.point.snapshot.id;
    if (usedSnapshotIds.has(snapId)) return;
    usedSnapshotIds.add(snapId);
    const diff = compareWithSnapshot(data, entry.point, activeRows);
    result.push({
      key: meta.key,
      periodLabel: meta.periodLabel,
      shortLabel: meta.shortLabel,
      label: exact ? meta.periodLabel : `较 ${entry.ld.ymd}`,
      exact,
      anchorDate: entry.ld.ymd,
      ...diff,
    });
  };

  const metaByKey = new Map(COMPARE_PERIODS.map((p) => [p.key, p]));

  const yestCand = findLatestInBand(yesterdayTarget.dayNum, weekCutoff.dayNum);
  pushPeriod(metaByKey.get('yesterday'), yestCand, yestCand?.ld.dayNum === yesterdayTarget.dayNum);

  const weekCand = findLatestInBand(weekCutoff.dayNum, monthCutoff.dayNum);
  pushPeriod(metaByKey.get('week'), weekCand, Boolean(weekCand && weekCand.ld.dayNum >= weekExactFloor.dayNum));

  const monthCand = findLatestInBand(monthCutoff.dayNum, quarterCutoff.dayNum);
  pushPeriod(metaByKey.get('month'), monthCand, Boolean(monthCand && monthCand.ld.dayNum >= monthExactFloor.dayNum));

  const quarterCand = findLatestInBand(quarterCutoff.dayNum, yearCutoff.dayNum);
  pushPeriod(metaByKey.get('quarter'), quarterCand, Boolean(quarterCand && quarterCand.ld.dayNum >= quarterExactFloor.dayNum));

  const yearCand = findLatestInBand(yearCutoff.dayNum, yearMaxFloor.dayNum - 1);
  pushPeriod(metaByKey.get('year'), yearCand, Boolean(yearCand && yearCand.ld.dayNum >= yearExactFloor.dayNum));

  const firstEver = priorDays[0];
  pushPeriod(metaByKey.get('all'), firstEver, true);

  return result;
}

/**
 * Build complete read-only dashboard view model from raw cloud backup JSON.
 */
export function buildDashboard(raw, now = Date.now()) {
  const data = normalizeSnapshot(raw);
  const currency = resolveCurrency(data.currencyCode);
  const groupById = new Map(data.groups.map((g) => [g.id, g]));
  const valuationById = new Map(data.valuations.map((v) => [v.id, v]));
  const sortedGroups = [...data.groups].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));

  const isLiabilityAccount = (account) => Boolean(groupById.get(account.groupId)?.isLiability);

  let assets = 0;
  let liabilities = 0;
  let cash = 0;
  let locked = 0;
  let invested = 0;
  let totalInvestmentPnl = 0;
  let hasInvestmentAccounts = false;

  const activeRows = [];
  const disabledRows = [];

  for (const account of [...data.accounts].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))) {
    const group = groupById.get(account.groupId) || null;
    const liability = Boolean(group?.isLiability);
    const stored = balanceAt(data, account.id, Number.MAX_SAFE_INTEGER) ?? 0;
    const display = displayAmount(stored, liability);
    const counted = Boolean(account.includeInTotal) && !account.isDisabled;
    const isInvestment = account.kind === 'INVESTMENT';
    const netInvested = isInvestment ? netInvestedAt(data, account, Number.MAX_SAFE_INTEGER) : null;
    const pnl = isInvestment && netInvested != null ? stored - netInvested : null;
    const calendarLockDiff = account.lockedUntil != null ? daysBetweenLocal(now, account.lockedUntil) : 0;
    const lockDays = calendarLockDiff > 0 ? calendarLockDiff : null;

    const row = {
      account,
      group,
      colorIndex: group?.colorIndex ?? 0,
      liability,
      stored,
      display,
      counted,
      isInvestment,
      netInvested,
      pnl,
      lockDays,
    };

    if (account.isDisabled) {
      disabledRows.push(row);
    } else {
      activeRows.push(row);
      if (counted) {
        if (liability) {
          liabilities += stored;
        } else {
          assets += stored;
          if (isInvestment) invested += stored;
          else if (account.lockedUntil && account.lockedUntil > now) locked += stored;
          else cash += stored;
        }
        if (isInvestment && pnl != null) {
          hasInvestmentAccounts = true;
          totalInvestmentPnl += pnl;
        }
      }
    }
  }

  const netWorth = assets + liabilities;
  const debtDisplay = -liabilities;
  const debtRatio = assets > 0 ? debtDisplay / assets : 0;

  // Group breakdown preserving Android sortOrder; clamp negative balances for allocation share
  const rowsByGroup = new Map();
  for (const row of activeRows) {
    const list = rowsByGroup.get(row.account.groupId) || [];
    list.push(row);
    rowsByGroup.set(row.account.groupId, list);
  }

  const groupsPre = sortedGroups.map((group) => {
    const rows = rowsByGroup.get(group.id) || [];
    const countedRows = rows.filter((r) => r.counted);
    const subtotal = countedRows.reduce((sum, r) => sum + r.display, 0);
    const positiveValue = !group.isLiability
      ? countedRows.reduce((sum, r) => sum + Math.max(0, r.display), 0)
      : 0;
    return { group, rows, subtotal, positiveValue };
  });

  const totalPositiveAssets = groupsPre.reduce((sum, g) => sum + g.positiveValue, 0);

  const groups = groupsPre.map(({ positiveValue, ...g }) => ({
    ...g,
    positiveValue,
    share: !g.group.isLiability && totalPositiveAssets > 0 && positiveValue > 0
      ? positiveValue / totalPositiveAssets
      : 0,
  }));

  const allocation = groups
    .filter((g) => !g.group.isLiability && g.positiveValue > 0)
    .map((g) => ({
      group: g.group,
      value: g.positiveValue,
      share: g.share,
    }))
    .sort((a, b) => b.value - a.value);

  // Stocktake trend series (exact same snapshotTotals rule as Ledger.kt)
  const itemsBySnapshot = new Map();
  for (const item of data.snapshotItems) {
    const list = itemsBySnapshot.get(item.snapshotId) || [];
    list.push(item);
    itemsBySnapshot.set(item.snapshotId, list);
  }
  const accountById = new Map(data.accounts.map((a) => [a.id, a]));

  const history = [...data.snapshots]
    .sort((a, b) => a.at - b.at)
    .map((snapshot) => {
      const items = itemsBySnapshot.get(snapshot.id) || [];
      let sAssets = 0;
      let sLiabilities = 0;
      const details = [];
      for (const item of items) {
        const val = valuationById.get(item.valuationId);
        const acc = accountById.get(item.accountId);
        if (!val || !acc) continue;
        const liability = isLiabilityAccount(acc);
        if (item.included) {
          if (liability) sLiabilities += val.value;
          else sAssets += val.value;
        }
        details.push({
          account: acc,
          group: groupById.get(acc.groupId) || null,
          included: Boolean(item.included),
          liability,
          stored: val.value,
          display: displayAmount(val.value, liability),
        });
      }
      return {
        snapshot,
        assets: sAssets,
        liabilities: -sLiabilities,
        netWorth: sAssets + sLiabilities,
        details: details.sort((a, b) => b.display - a.display),
      };
    });

  // Add delta from previous stocktake
  for (let i = 0; i < history.length; i += 1) {
    history[i].delta = i > 0 ? history[i].netWorth - history[i - 1].netWorth : null;
  }

  const lastSnapshot = history.at(-1) || null;
  const lastComparison = lastSnapshot ? compareWithSnapshot(data, lastSnapshot, activeRows) : null;
  const changeSinceLast = lastComparison ? lastComparison.delta : null;
  const movementsSinceLast = lastComparison ? lastComparison.movements : [];
  const comparisons = buildComparisons(data, history, activeRows, now);

  // Goal progress & estimated months matching Android GoalProgress.kt (183d window, >=28d span, 30.44d month)
  let goal = null;
  if (data.netWorthGoal != null && data.netWorthGoal > 0) {
    const target = data.netWorthGoal;
    const remaining = Math.max(0, target - netWorth);
    const reached = netWorth >= target;
    const fraction = Math.max(0, Math.min(1, netWorth / target));
    let monthsToGo = null;
    if (!reached && remaining > 0 && history.length >= 2) {
      const latest = history.at(-1);
      const halfYearFloor = latest.snapshot.at - 183 * DAY_MS;
      const first = history.find((p) => p.snapshot.at >= halfYearFloor) || latest;
      const spanDays = (latest.snapshot.at - first.snapshot.at) / DAY_MS;
      if (spanDays >= 28) {
        const perMonth = ((latest.netWorth - first.netWorth) / spanDays) * 30.44;
        if (perMonth > 0) {
          const est = Math.ceil(remaining / perMonth);
          if (est <= 600) monthsToGo = Math.max(1, est);
        }
      }
    }
    goal = { target, netWorth, remaining, reached, fraction, monthsToGo };
  }

  return {
    raw: data,
    currency,
    totals: { assets, liabilities, debtDisplay, netWorth, debtRatio },
    liquidity: { cash, locked, invested, total: cash + locked + invested },
    investmentSummary: { hasInvestmentAccounts, totalPnl: totalInvestmentPnl },
    groups,
    allocation,
    activeAccountsCount: activeRows.length,
    disabledRows,
    history,
    lastSnapshot,
    lastComparison,
    changeSinceLast,
    movementsSinceLast,
    comparisons,
    goal,
  };
}

/** Build detailed read-only history for a single account modal. */
export function buildAccountDetail(dashboard, accountId) {
  const data = dashboard.raw;
  const account = data.accounts.find((a) => a.id === accountId);
  if (!account) return null;
  const group = data.groups.find((g) => g.id === account.groupId) || null;
  const liability = Boolean(group?.isLiability);
  const stored = balanceAt(data, account.id, Number.MAX_SAFE_INTEGER) ?? 0;
  const display = displayAmount(stored, liability);
  const isInvestment = account.kind === 'INVESTMENT';
  const netInvested = isInvestment ? netInvestedAt(data, account, Number.MAX_SAFE_INTEGER) : null;
  const pnl = isInvestment && netInvested != null ? stored - netInvested : null;

  const valuations = data.valuations
    .filter((v) => v.accountId === account.id)
    .sort((a, b) => a.at - b.at);
  const flows = data.flows
    .filter((f) => involves(f, account.id))
    .sort((a, b) => a.at - b.at);

  const series = [];
  let vi = 0;
  let fi = 0;
  let bal = null;
  while (vi < valuations.length || fi < flows.length) {
    const at = Math.min(
      vi < valuations.length ? valuations[vi].at : Number.MAX_SAFE_INTEGER,
      fi < flows.length ? flows[fi].at : Number.MAX_SAFE_INTEGER,
    );
    while (fi < flows.length && flows[fi].at === at) {
      if (bal != null) bal += flowDelta(flows[fi], account.id);
      fi += 1;
    }
    if (vi < valuations.length && valuations[vi].at === at) {
      bal = valuations[vi].value;
      vi += 1;
      while (vi < valuations.length && valuations[vi].at === at) vi += 1;
    }
    if (at >= account.baselineAt && bal != null) {
      series.push({ at, value: displayAmount(bal, liability) });
    }
  }

  const accountNames = new Map(data.accounts.map((a) => [a.id, a.name]));
  const customCats = data.billCategories || [];
  const recentFlows = [...flows].reverse().slice(0, 20).map((f) => {
    const isIncome = f.kind === 'INCOME';
    const categoryLabel = f.category ? resolveBillCategoryLabel(f.category, isIncome, customCats) : null;
    const offsetCategoryLabel = f.offsetCategory
      ? resolveBillCategoryLabel(f.offsetCategory, false, customCats)
      : null;
    return {
      ...f,
      delta: flowDelta(f, account.id),
      fromName: f.fromAccountId ? (accountNames.get(f.fromAccountId) || '其他账户') : '外部',
      toName: f.toAccountId ? (accountNames.get(f.toAccountId) || '其他账户') : '外部',
      categoryLabel,
      offsetCategoryLabel,
      kindLabel: formatFlowKindLabel(f, customCats),
    };
  });

  const recentValuations = [...valuations].reverse().slice(0, 20).map((v) => ({
    ...v,
    display: displayAmount(v.value, liability),
    isBaseline: v.at === account.baselineAt,
  }));

  return {
    account,
    group,
    liability,
    stored,
    display,
    isInvestment,
    netInvested,
    pnl,
    series,
    recentFlows,
    recentValuations,
  };
}

/**
 * Filter stocktake history points by range token ('3m' | '6m' | '1y' | 'all'),
 * matching Android `NetWorthTrend.period`:
 *   - 3m = 92d, 6m = 183d, 1y = 366d.
 *   - Includes `history[firstIn - 1]` as the opening baseline anchor when `firstIn > 0`.
 *   - Returns `[]` honestly when `[cutoff, now]` contains no stocktakes at all.
 */
export function filterHistoryByRange(history, range, now = Date.now()) {
  if (!Array.isArray(history) || !history.length) return [];
  if (range === 'all') return history;
  const days = range === '3m' ? 92 : range === '6m' ? 183 : 366;
  const cutoff = now - days * DAY_MS;
  const firstIn = history.findIndex((p) => p.snapshot.at >= cutoff);
  if (firstIn < 0) return [];
  if (firstIn === 0) return history.slice();
  return history.slice(firstIn - 1);
}
