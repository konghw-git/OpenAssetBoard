/**
 * Pure read-only ledger calculation engine for the Gain Asset Dashboard.
 * Every formula matches Android's `com.assetboard.domain.Ledger` and `LedgerData` cent-for-cent:
 *   - balance(t) = latest valuation with at <= t, plus flows strictly after it and at <= t.
 *   - netInvested(t) = (baselineCost ?? baselineValue) + contributions of flows in (baselineAt, t].
 *   - liabilities are stored as negative cents and displayed as positive debt amounts.
 */

export const GROUP_COLORS_LIGHT = [
  '#2E7D67', '#5478AE', '#B8893A', '#BE6652',
  '#8470B3', '#3E8E9E', '#AE6485', '#788A4A',
];

export const GROUP_COLORS_DARK = [
  '#6CC9B0', '#8FACE6', '#EBC06A', '#E8907E',
  '#B7A0E2', '#74CBDA', '#E09FB9', '#B2BE80',
];

export const FLOW_KINDS = {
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

export function normalizeSnapshot(raw) {
  const src = raw && typeof raw === 'object' ? raw : {};
  return {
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

/** Change in account balance caused by a flow. */
export function flowDelta(flow, accountId) {
  let d = 0;
  if (flow.toAccountId === accountId) d += (flow.amount || 0) - (flow.fee || 0);
  if (flow.fromAccountId === accountId) d -= (flow.amount || 0);
  return d;
}

/** Change in net invested capital caused by a flow. */
export function flowContribution(flow, accountId) {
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

export function displayAmount(stored, isLiability) {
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

export function groupColor(index, dark = false) {
  const palette = dark ? GROUP_COLORS_DARK : GROUP_COLORS_LIGHT;
  const i = ((index % palette.length) + palette.length) % palette.length;
  return palette[i];
}

/**
 * Build complete read-only dashboard view model from raw cloud backup JSON.
 */
export function buildDashboard(raw, now = Date.now()) {
  const data = normalizeSnapshot(raw);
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
    const lockDays = account.lockedUntil && account.lockedUntil > now
      ? Math.ceil((account.lockedUntil - now) / 86400000)
      : null;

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

  // Group breakdown preserving Android sortOrder
  const rowsByGroup = new Map();
  for (const row of activeRows) {
    const list = rowsByGroup.get(row.account.groupId) || [];
    list.push(row);
    rowsByGroup.set(row.account.groupId, list);
  }

  const groups = sortedGroups.map((group) => {
    const rows = rowsByGroup.get(group.id) || [];
    const subtotal = rows.filter((r) => r.counted).reduce((sum, r) => sum + r.display, 0);
    const share = !group.isLiability && assets > 0 && subtotal > 0 ? subtotal / assets : 0;
    return { group, rows, subtotal, share };
  });

  const allocation = groups
    .filter((g) => !g.group.isLiability && g.subtotal > 0)
    .map((g) => ({
      group: g.group,
      value: g.subtotal,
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
  const changeSinceLast = lastSnapshot ? netWorth - lastSnapshot.netWorth : null;

  // Movements since last stocktake (matches LedgerData.accountMovements)
  const movementsSinceLast = lastSnapshot
    ? activeRows
      .filter((r) => r.counted)
      .map((r) => {
        const startAt = Math.max(lastSnapshot.snapshot.at, r.account.baselineAt);
        const start = balanceAt(data, r.account.id, startAt) ?? r.stored;
        const change = r.stored - start;
        return {
          account: r.account,
          group: r.group,
          liability: r.liability,
          startDisplay: displayAmount(start, r.liability),
          endDisplay: r.display,
          change,
        };
      })
      .filter((m) => m.change !== 0)
      .sort((a, b) => Math.abs(b.change) - Math.abs(a.change))
    : [];

  // Goal progress & estimated months from stocktake pace
  let goal = null;
  if (data.netWorthGoal != null && data.netWorthGoal > 0) {
    const target = data.netWorthGoal;
    const remaining = Math.max(0, target - netWorth);
    const reached = netWorth >= target;
    const fraction = Math.max(0, Math.min(1, netWorth / target));
    let monthsToGo = null;
    if (!reached && history.length >= 2) {
      const first = history[0];
      const latest = history.at(-1);
      const spanDays = (latest.snapshot.at - first.snapshot.at) / 86400000;
      const gain = latest.netWorth - first.netWorth;
      if (spanDays >= 14 && gain > 0) {
        const monthlyRate = gain / (spanDays / 30.4375);
        if (monthlyRate > 0) {
          const est = Math.ceil(remaining / monthlyRate);
          if (est > 0 && est <= 600) monthsToGo = est;
        }
      }
    }
    goal = { target, netWorth, remaining, reached, fraction, monthsToGo };
  }

  return {
    raw: data,
    totals: { assets, liabilities, debtDisplay, netWorth, debtRatio },
    liquidity: { cash, locked, invested, total: cash + locked + invested },
    investmentSummary: { hasInvestmentAccounts, totalPnl: totalInvestmentPnl },
    groups,
    allocation,
    activeAccountsCount: activeRows.length,
    disabledRows,
    history,
    lastSnapshot,
    changeSinceLast,
    movementsSinceLast,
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
  const recentFlows = [...flows].reverse().slice(0, 20).map((f) => ({
    ...f,
    delta: flowDelta(f, account.id),
    fromName: f.fromAccountId ? (accountNames.get(f.fromAccountId) || '其他账户') : '外部',
    toName: f.toAccountId ? (accountNames.get(f.toAccountId) || '其他账户') : '外部',
    kindLabel: FLOW_KINDS[f.kind] || f.kind,
  }));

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

/** Filter stocktake history points by range token ('3m' | '6m' | '1y' | 'all'). */
export function filterHistoryByRange(history, range, now = Date.now()) {
  if (!history.length || range === 'all') return history;
  const days = range === '3m' ? 92 : range === '6m' ? 184 : 366;
  const cutoff = now - days * 86400000;
  const filtered = history.filter((p) => p.snapshot.at >= cutoff);
  return filtered.length >= 2 ? filtered : history.slice(-Math.min(history.length, 2));
}
