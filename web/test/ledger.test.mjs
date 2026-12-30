import test from 'node:test';
import assert from 'node:assert/strict';
import * as ledgerMod from '../public/ledger.js';
import {
  balanceAt,
  buildAccountDetail,
  buildDashboard,
  filterHistoryByRange,
  formatCompactMoney,
  formatMoney,
  netInvestedAt,
} from '../public/ledger.js';

function sampleLedger() {
  const day = 86400000;
  const t0 = Date.UTC(2026, 0, 1);
  const t1 = t0 + 30 * day;
  const t2 = t0 + 60 * day;
  const t3 = t0 + 75 * day;
  return {
    formatVersion: 17,
    schemaVersion: 15,
    netWorthGoal: 10000000, // 100,000.00
    groups: [
      { id: 'g-cash', name: '现金账户', isLiability: false, colorIndex: 0, sortOrder: 0 },
      { id: 'g-inv', name: '投资账户', isLiability: false, colorIndex: 4, sortOrder: 1 },
      { id: 'g-debt', name: '负债账户', isLiability: true, colorIndex: 3, sortOrder: 2 },
    ],
    accounts: [
      { id: 'a-cash', groupId: 'g-cash', name: '工资卡', kind: 'NORMAL', institution: '招行', baselineAt: t0, includeInTotal: true, isDisabled: false, sortOrder: 0 },
      { id: 'a-lock', groupId: 'g-cash', name: '定期存款', kind: 'NORMAL', lockedUntil: t3 + 10 * day, baselineAt: t0, includeInTotal: true, isDisabled: false, sortOrder: 1 },
      { id: 'a-inv', groupId: 'g-inv', name: '沪深300', kind: 'INVESTMENT', baselineAt: t0, baselineCost: 2000000, includeInTotal: true, isDisabled: false, sortOrder: 0 },
      { id: 'a-debt', groupId: 'g-debt', name: '信用卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: false, sortOrder: 0 },
      { id: 'a-off', groupId: 'g-cash', name: '代管资金', kind: 'NORMAL', baselineAt: t0, includeInTotal: false, isDisabled: false, sortOrder: 2 },
      { id: 'a-old', groupId: 'g-cash', name: '旧卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: true, sortOrder: 3 },
    ],
    valuations: [
      { id: 'v1', accountId: 'a-cash', at: t0, value: 1000000 },
      { id: 'v2', accountId: 'a-lock', at: t0, value: 500000 },
      { id: 'v3', accountId: 'a-inv', at: t0, value: 2000000 },
      { id: 'v4', accountId: 'a-debt', at: t0, value: -300000 },
      { id: 'v5', accountId: 'a-off', at: t0, value: 999900 },
      { id: 'v6', accountId: 'a-old', at: t0, value: 111100 },
      // Snapshot 1 valuations at t1
      { id: 'vs1-1', accountId: 'a-cash', at: t1, value: 1100000, snapshotId: 's1' },
      { id: 'vs1-2', accountId: 'a-lock', at: t1, value: 500000, snapshotId: 's1' },
      { id: 'vs1-3', accountId: 'a-inv', at: t1, value: 2200000, snapshotId: 's1' },
      { id: 'vs1-4', accountId: 'a-debt', at: t1, value: -250000, snapshotId: 's1' },
      // Snapshot 2 valuations at t2
      { id: 'vs2-1', accountId: 'a-cash', at: t2, value: 1200000, snapshotId: 's2' },
      { id: 'vs2-2', accountId: 'a-lock', at: t2, value: 500000, snapshotId: 's2' },
      { id: 'vs2-3', accountId: 'a-inv', at: t2, value: 2600000, snapshotId: 's2' },
      { id: 'vs2-4', accountId: 'a-debt', at: t2, value: -200000, snapshotId: 's2' },
    ],
    flows: [
      // Buy 2000.00 into investment from cash with 10.00 fee borne by TO (investor pays fee)
      { id: 'f1', kind: 'BUY', fromAccountId: 'a-cash', toAccountId: 'a-inv', amount: 200000, fee: 1000, feeOn: 'TO', at: t1 + 5 * day },
      // Post-snapshot income into cash at t3
      { id: 'f2', kind: 'INCOME', fromAccountId: null, toAccountId: 'a-cash', amount: 150000, fee: 0, feeOn: 'FROM', at: t3 },
    ],
    snapshots: [
      { id: 's1', at: t1, note: '第一次盘点' },
      { id: 's2', at: t2, note: '第二次盘点' },
    ],
    snapshotItems: [
      { snapshotId: 's1', accountId: 'a-cash', valuationId: 'vs1-1', included: true },
      { snapshotId: 's1', accountId: 'a-lock', valuationId: 'vs1-2', included: true },
      { snapshotId: 's1', accountId: 'a-inv', valuationId: 'vs1-3', included: true },
      { snapshotId: 's1', accountId: 'a-debt', valuationId: 'vs1-4', included: true },
      { snapshotId: 's2', accountId: 'a-cash', valuationId: 'vs2-1', included: true },
      { snapshotId: 's2', accountId: 'a-lock', valuationId: 'vs2-2', included: true },
      { snapshotId: 's2', accountId: 'a-inv', valuationId: 'vs2-3', included: true },
      { snapshotId: 's2', accountId: 'a-debt', valuationId: 'vs2-4', included: true },
    ],
    _times: { t0, t1, t2, t3 },
  };
}

test('balanceAt anchors on latest valuation and applies strictly later flows', () => {
  const data = sampleLedger();
  const { t1, t2, t3 } = data._times;
  assert.equal(balanceAt(data, 'a-cash', t1), 1100000);
  // Between t1 and t2: f1 reduces cash by 200000
  assert.equal(balanceAt(data, 'a-cash', t2 - 1), 900000);
  // At t2: valuation overrides anchor to 1200000
  assert.equal(balanceAt(data, 'a-cash', t2), 1200000);
  // At t3: f2 adds 150000
  assert.equal(balanceAt(data, 'a-cash', t3), 1350000);
});

test('netInvestedAt matches Android Ledger fee rules', () => {
  const data = sampleLedger();
  const inv = data.accounts.find((a) => a.id === 'a-inv');
  // Baseline cost 2000000 + buy 200000 (fee 1000 borne by TO -> contribution is full 200000)
  assert.equal(netInvestedAt(data, inv), 2200000);
});

test('buildDashboard computes totals, liquidity, PnL, history, movements and goal accurately', () => {
  const data = sampleLedger();
  const dash = buildDashboard(data, data._times.t3);

  // Counted assets: cash 1350000 + lock 500000 + inv 2600000 = 4450000
  assert.equal(dash.totals.assets, 4450000);
  // Counted liabilities: -200000 stored -> 200000 display
  assert.equal(dash.totals.liabilities, -200000);
  assert.equal(dash.totals.debtDisplay, 200000);
  assert.equal(dash.totals.netWorth, 4250000);

  // Excluded & disabled accounts never enter netWorth
  assert.equal(dash.disabledRows.length, 1);
  assert.equal(dash.activeAccountsCount, 5);

  // Liquidity splits spendable cash, locked funds and investment
  assert.equal(dash.liquidity.cash, 1350000);
  assert.equal(dash.liquidity.locked, 500000);
  assert.equal(dash.liquidity.invested, 2600000);

  // Investment PnL: 2600000 - 2200000 = 400000
  assert.equal(dash.investmentSummary.hasInvestmentAccounts, true);
  assert.equal(dash.investmentSummary.totalPnl, 400000);

  // Snapshot history & post-snapshot movement (+150000 income into cash)
  assert.equal(dash.history.length, 2);
  assert.equal(dash.history[0].netWorth, 3550000);
  assert.equal(dash.history[1].netWorth, 4100000);
  assert.equal(dash.history[1].delta, 550000);
  assert.equal(dash.changeSinceLast, 150000);
  assert.equal(dash.movementsSinceLast.length, 1);
  assert.equal(dash.movementsSinceLast[0].account.id, 'a-cash');
  assert.equal(dash.movementsSinceLast[0].change, 150000);

  // Goal progress
  assert.equal(dash.goal.target, 10000000);
  assert.equal(dash.goal.remaining, 5750000);
  assert.equal(dash.goal.reached, false);
  assert.ok(dash.goal.monthsToGo > 0);
});

test('buildAccountDetail replays valuation and flow history accurately', () => {
  const data = sampleLedger();
  const dash = buildDashboard(data, data._times.t3);
  const detail = buildAccountDetail(dash, 'a-inv');
  assert.equal(detail.display, 2600000);
  assert.equal(detail.netInvested, 2200000);
  assert.equal(detail.pnl, 400000);
  assert.ok(detail.series.length >= 3);
  assert.equal(detail.recentFlows.length, 1);
});

test('filterHistoryByRange and formatters handle empty and boundary inputs cleanly', () => {
  const emptyDash = buildDashboard({});
  assert.equal(emptyDash.totals.netWorth, 0);
  assert.equal(emptyDash.history.length, 0);
  assert.deepEqual(filterHistoryByRange([], '3m'), []);
  assert.equal(formatMoney(1848213), '18,482.13');
  assert.equal(formatMoney(-500, { signed: true }), '-5.00');
  assert.equal(formatMoney(500, { signed: true }), '+5.00');
  assert.equal(formatCompactMoney(125000000), '125万');
});

test('compareWithSnapshot and movementsSinceLast reconcile exactly when accounts are added, disabled, or toggled', () => {
  const day = 86400000;
  const t0 = Date.UTC(2026, 0, 1);
  const tSnap = t0 + 10 * day;
  const tNow = t0 + 20 * day;

  const raw = {
    groups: [
      { id: 'g-cash', name: '现金', isLiability: false, colorIndex: 0, sortOrder: 0 },
      { id: 'g-debt', name: '负债', isLiability: true, colorIndex: 3, sortOrder: 1 },
    ],
    accounts: [
      { id: 'a-stay', groupId: 'g-cash', name: '主力卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: false, sortOrder: 0 },
      { id: 'a-new', groupId: 'g-cash', name: '新开卡', kind: 'NORMAL', baselineAt: tSnap + 2 * day, includeInTotal: true, isDisabled: false, sortOrder: 1 },
      { id: 'a-dis', groupId: 'g-cash', name: '已停用卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: true, sortOrder: 2 },
      { id: 'a-out', groupId: 'g-cash', name: '移出统计卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: false, isDisabled: false, sortOrder: 3 },
      { id: 'a-in', groupId: 'g-cash', name: '新纳入卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: false, sortOrder: 4 },
      { id: 'a-debt', groupId: 'g-debt', name: '信用卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: false, sortOrder: 0 },
    ],
    valuations: [
      { id: 'v-stay', accountId: 'a-stay', at: tSnap, value: 1000000, snapshotId: 's1' },
      { id: 'v-dis', accountId: 'a-dis', at: tSnap, value: 300000, snapshotId: 's1' },
      { id: 'v-out', accountId: 'a-out', at: tSnap, value: 200000, snapshotId: 's1' },
      { id: 'v-in', accountId: 'a-in', at: tSnap, value: 400000, snapshotId: 's1' },
      { id: 'v-debt', accountId: 'a-debt', at: tSnap, value: -300000, snapshotId: 's1' },
      // Account opened after s1
      { id: 'v-new', accountId: 'a-new', at: tSnap + 2 * day, value: 500000 },
    ],
    flows: [
      { id: 'f-inc', kind: 'INCOME', fromAccountId: null, toAccountId: 'a-stay', amount: 150000, fee: 0, feeOn: 'TO', at: tSnap + 5 * day },
      { id: 'f-rep', kind: 'EXTERNAL_IN', fromAccountId: null, toAccountId: 'a-debt', amount: 200000, fee: 0, feeOn: 'TO', at: tSnap + 6 * day },
    ],
    snapshots: [{ id: 's1', at: tSnap }],
    snapshotItems: [
      { snapshotId: 's1', accountId: 'a-stay', valuationId: 'v-stay', included: true },
      { snapshotId: 's1', accountId: 'a-dis', valuationId: 'v-dis', included: true },
      { snapshotId: 's1', accountId: 'a-out', valuationId: 'v-out', included: true },
      { snapshotId: 's1', accountId: 'a-in', valuationId: 'v-in', included: false },
      { snapshotId: 's1', accountId: 'a-debt', valuationId: 'v-debt', included: true },
    ],
  };

  assert.equal(typeof ledgerMod.includedAccountsAt, 'function');
  assert.equal(typeof ledgerMod.compareWithSnapshot, 'function');

  const incMap = ledgerMod.includedAccountsAt(raw, 's1');
  assert.equal(incMap.get('a-stay'), 1000000);
  assert.equal(incMap.get('a-dis'), 300000);
  assert.equal(incMap.get('a-out'), 200000);
  assert.equal(incMap.has('a-in'), false);
  assert.equal(incMap.get('a-debt'), -300000);

  const dash = buildDashboard(raw, tNow);
  // Snapshot s1 netWorth = 1000000 + 300000 + 200000 - 300000 = 1200000
  assert.equal(dash.lastSnapshot.netWorth, 1200000);
  // Current netWorth = stay(1150000) + new(500000) + in(400000) + debt(-100000) = 1950000
  assert.equal(dash.totals.netWorth, 1950000);
  assert.equal(dash.changeSinceLast, 750000);

  const sumChanges = dash.movementsSinceLast.reduce((sum, m) => sum + m.change, 0);
  assert.equal(sumChanges, dash.changeSinceLast);
  assert.equal(dash.movementsSinceLast.length, 6);
});

test('buildComparisons skips same-day points, picks prior-day close, and never mislabels 14-month-old snapshot as week', () => {
  assert.equal(typeof ledgerMod.buildComparisons, 'function');

  const localTs = (y, m, d, hh = 12, mm = 0) => new Date(y, m - 1, d, hh, mm, 0, 0).getTime();
  const now = localTs(2026, 6, 15, 18, 0);
  const oldAt = localTs(2025, 4, 10, 20, 0); // ~14 months ago
  const yestMorning = localTs(2026, 6, 14, 9, 0);
  const yestClose = localTs(2026, 6, 14, 21, 30);
  const todayMorning = localTs(2026, 6, 15, 10, 0);

  const raw = {
    groups: [{ id: 'g1', name: '现金', isLiability: false, colorIndex: 0, sortOrder: 0 }],
    accounts: [{ id: 'a1', groupId: 'g1', name: '银行卡', kind: 'NORMAL', baselineAt: oldAt, includeInTotal: true, isDisabled: false, sortOrder: 0 }],
    valuations: [
      { id: 'v-old', accountId: 'a1', at: oldAt, value: 1000000, snapshotId: 's-old' },
      { id: 'v-ym', accountId: 'a1', at: yestMorning, value: 1800000, snapshotId: 's-ym' },
      { id: 'v-yc', accountId: 'a1', at: yestClose, value: 2000000, snapshotId: 's-yc' },
      { id: 'v-tm', accountId: 'a1', at: todayMorning, value: 2100000, snapshotId: 's-tm' },
    ],
    flows: [
      { id: 'f-today', kind: 'INCOME', fromAccountId: null, toAccountId: 'a1', amount: 100000, fee: 0, feeOn: 'TO', at: localTs(2026, 6, 15, 15, 0) },
    ],
    snapshots: [
      { id: 's-old', at: oldAt },
      { id: 's-ym', at: yestMorning },
      { id: 's-yc', at: yestClose },
      { id: 's-tm', at: todayMorning },
    ],
    snapshotItems: [
      { snapshotId: 's-old', accountId: 'a1', valuationId: 'v-old', included: true },
      { snapshotId: 's-ym', accountId: 'a1', valuationId: 'v-ym', included: true },
      { snapshotId: 's-yc', accountId: 'a1', valuationId: 'v-yc', included: true },
      { snapshotId: 's-tm', accountId: 'a1', valuationId: 'v-tm', included: true },
    ],
  };

  const dash = buildDashboard(raw, now);
  // Current net worth = 2200000
  assert.equal(dash.totals.netWorth, 2200000);
  assert.ok(Array.isArray(dash.comparisons));

  const keys = dash.comparisons.map((c) => c.key);
  // Must NOT mislabel 14-month-old s-old as 'week', 'month', or 'quarter'!
  assert.equal(keys.includes('week'), false);
  assert.equal(keys.includes('month'), false);
  assert.equal(keys.includes('quarter'), false);
  assert.deepEqual(keys, ['yesterday', 'year']);

  // Yesterday must anchor on prior-day close (s-yc = 2,000,000), skipping today's s-tm and yesterday's morning s-ym
  const yest = dash.comparisons[0];
  assert.equal(yest.anchorSnapshot.id, 's-yc');
  assert.equal(yest.exact, true);
  assert.equal(yest.label, '较昨日');
  assert.equal(yest.delta, 200000);
  assert.ok(Math.abs(yest.pct - 10) < 1e-6);

  // When latest prior-day stocktake is 3 days ago, exact is false and label uses date
  const threeDaysAgo = localTs(2026, 6, 12, 20, 0);
  const nonExactDash = buildDashboard({
    groups: raw.groups,
    accounts: [{ ...raw.accounts[0], baselineAt: threeDaysAgo }],
    valuations: [{ id: 'v3', accountId: 'a1', at: threeDaysAgo, value: 2000000, snapshotId: 's3' }],
    flows: raw.flows,
    snapshots: [{ id: 's3', at: threeDaysAgo }],
    snapshotItems: [{ snapshotId: 's3', accountId: 'a1', valuationId: 'v3', included: true }],
  }, now);
  assert.equal(nonExactDash.comparisons[0].exact, false);
  assert.equal(nonExactDash.comparisons[0].label, '较 2026-06-12');
});

test('goal monthsToGo matches Android GoalProgress 183-day window and 28-day minimum span', () => {
  const day = 86400000;
  const t0 = Date.UTC(2025, 0, 1);

  // 1) Span < 28 days (20 days) -> must return null
  const shortSpanDash = buildDashboard({
    netWorthGoal: 10000000,
    groups: [{ id: 'g1', name: '现金', isLiability: false, colorIndex: 0, sortOrder: 0 }],
    accounts: [{ id: 'a1', groupId: 'g1', name: '卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: false }],
    valuations: [
      { id: 'v1', accountId: 'a1', at: t0, value: 1000000, snapshotId: 's1' },
      { id: 'v2', accountId: 'a1', at: t0 + 20 * day, value: 2000000, snapshotId: 's2' },
    ],
    snapshots: [{ id: 's1', at: t0 }, { id: 's2', at: t0 + 20 * day }],
    snapshotItems: [
      { snapshotId: 's1', accountId: 'a1', valuationId: 'v1', included: true },
      { snapshotId: 's2', accountId: 'a1', valuationId: 'v2', included: true },
    ],
  }, t0 + 21 * day);
  assert.equal(shortSpanDash.goal.monthsToGo, null);

  // 2) Old slow snapshot 300 days ago, recent half-year snapshots 60 days apart within 183d window
  const tOld = t0;
  const tHalfStart = t0 + 240 * day;
  const tLatest = t0 + 300 * day;
  const halfYearDash = buildDashboard({
    netWorthGoal: 8000000,
    groups: [{ id: 'g1', name: '现金', isLiability: false, colorIndex: 0, sortOrder: 0 }],
    accounts: [{ id: 'a1', groupId: 'g1', name: '卡', kind: 'NORMAL', baselineAt: tOld, includeInTotal: true, isDisabled: false }],
    valuations: [
      { id: 'v0', accountId: 'a1', at: tOld, value: 1900000, snapshotId: 's0' },
      { id: 'v1', accountId: 'a1', at: tHalfStart, value: 2000000, snapshotId: 's1' },
      { id: 'v2', accountId: 'a1', at: tLatest, value: 3000000, snapshotId: 's2' },
    ],
    snapshots: [
      { id: 's0', at: tOld },
      { id: 's1', at: tHalfStart },
      { id: 's2', at: tLatest },
    ],
    snapshotItems: [
      { snapshotId: 's0', accountId: 'a1', valuationId: 'v0', included: true },
      { snapshotId: 's1', accountId: 'a1', valuationId: 'v1', included: true },
      { snapshotId: 's2', accountId: 'a1', valuationId: 'v2', included: true },
    ],
  }, tLatest);
  // Remaining = 5,000,000; recent 60d gain = 1,000,000 -> perMonth = (1,000,000 / 60) * 30.44 = 507,333.33 -> ceil(5,000,000 / 507,333.33) = 10
  assert.equal(halfYearDash.goal.monthsToGo, 10);
});

test('filterHistoryByRange anchors onhistory[firstIn - 1], uses 183d for 6m, and returns [] when range has no stocktakes', () => {
  const day = 86400000;
  const now = Date.UTC(2026, 6, 1);
  const history = [
    { snapshot: { id: 's-2y', at: now - 730 * day }, netWorth: 100 },
    { snapshot: { id: 's-pre6m', at: now - 184 * day }, netWorth: 200 },
    { snapshot: { id: 's-in6m', at: now - 120 * day }, netWorth: 300 },
    { snapshot: { id: 's-in3m', at: now - 30 * day }, netWorth: 400 },
  ];

  // 6m (183 days): firstIn is index 2 (120d ago), so it includes index 1 (184d ago) as period start anchor!
  const sixM = filterHistoryByRange(history, '6m', now);
  assert.deepEqual(sixM.map((p) => p.snapshot.id), ['s-pre6m', 's-in6m', 's-in3m']);

  // No stocktake in range (e.g. only 2-year-old stocktakes when viewing 3m) -> honest empty array
  const staleHistory = [
    { snapshot: { id: 's-old-1', at: now - 800 * day }, netWorth: 100 },
    { snapshot: { id: 's-old-2', at: now - 700 * day }, netWorth: 150 },
  ];
  assert.deepEqual(filterHistoryByRange(staleHistory, '3m', now), []);
});

test('allocation clamps negative asset balances so group shares never exceed 100%', () => {
  const t0 = Date.UTC(2026, 0, 1);
  const dash = buildDashboard({
    groups: [
      { id: 'g-a', name: '现金组', isLiability: false, colorIndex: 0, sortOrder: 0 },
      { id: 'g-b', name: '透支组', isLiability: false, colorIndex: 1, sortOrder: 1 },
      { id: 'g-c', name: '理财组', isLiability: false, colorIndex: 2, sortOrder: 2 },
    ],
    accounts: [
      { id: 'a1', groupId: 'g-a', name: '储蓄卡', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: false },
      { id: 'a2', groupId: 'g-a', name: '透支白条', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: false },
      { id: 'b1', groupId: 'g-b', name: '负余额账户', kind: 'NORMAL', baselineAt: t0, includeInTotal: true, isDisabled: false },
      { id: 'c1', groupId: 'g-c', name: '稳健理财', kind: 'INVESTMENT', baselineAt: t0, includeInTotal: true, isDisabled: false },
    ],
    valuations: [
      { id: 'v1', accountId: 'a1', at: t0, value: 1000000 },
      { id: 'v2', accountId: 'a2', at: t0, value: -400000 },
      { id: 'v3', accountId: 'b1', at: t0, value: -300000 },
      { id: 'v4', accountId: 'c1', at: t0, value: 1000000 },
    ],
  }, t0);

  assert.equal(dash.allocation.length, 2);
  assert.equal(dash.allocation[0].value, 1000000);
  assert.equal(dash.allocation[1].value, 1000000);
  assert.equal(dash.allocation[0].share, 0.5);
  assert.equal(dash.allocation[1].share, 0.5);
  const shareSum = dash.allocation.reduce((s, item) => s + item.share, 0);
  assert.ok(Math.abs(shareSum - 1) < 1e-9);
});

test('supports bill categories, custom billCategories, refund offsetCategory, calendar lockDays, and currencyCode', () => {
  const now = new Date(2026, 5, 15, 22, 0, 0, 0).getTime();
  const nextDayLate = new Date(2026, 5, 16, 23, 30, 0, 0).getTime(); // 25.5h later, but 1 calendar day!
  const sameDayLate = new Date(2026, 5, 15, 23, 50, 0, 0).getTime(); // 0 calendar days
  const t0 = new Date(2026, 5, 1, 10, 0, 0, 0).getTime();

  const dash = buildDashboard({
    currencyCode: 'USD',
    billCategories: [
      { key: 'pet', label: '宠物', income: false },
    ],
    groups: [{ id: 'g1', name: '现金', isLiability: false, colorIndex: 0, sortOrder: 0 }],
    accounts: [
      { id: 'a-next', groupId: 'g1', name: '明日到期', kind: 'NORMAL', lockedUntil: nextDayLate, baselineAt: t0, includeInTotal: true, isDisabled: false, sortOrder: 0 },
      { id: 'a-same', groupId: 'g1', name: '今日到期', kind: 'NORMAL', lockedUntil: sameDayLate, baselineAt: t0, includeInTotal: true, isDisabled: false, sortOrder: 1 },
    ],
    valuations: [
      { id: 'v1', accountId: 'a-next', at: t0, value: 500000 },
      { id: 'v2', accountId: 'a-same', at: t0, value: 200000 },
    ],
    flows: [
      { id: 'f-food', kind: 'EXPENSE', fromAccountId: 'a-next', toAccountId: null, amount: 3500, category: 'food', at: t0 + 1000 },
      { id: 'f-pet', kind: 'EXPENSE', fromAccountId: 'a-next', toAccountId: null, amount: 8000, category: 'pet', at: t0 + 2000 },
      { id: 'f-ref', kind: 'INCOME', fromAccountId: null, toAccountId: 'a-next', amount: 5000, category: 'refund', offsetCategory: 'shopping', at: t0 + 3000 },
    ],
  }, now);

  assert.equal(dash.currency.code, 'USD');
  assert.equal(dash.currency.symbol, '$');

  const rows = dash.groups[0].rows;
  assert.equal(rows[0].lockDays, 1);
  assert.equal(rows[1].lockDays, null);

  const detail = buildAccountDetail(dash, 'a-next');
  const byId = new Map(detail.recentFlows.map((f) => [f.id, f]));
  assert.equal(byId.get('f-food').kindLabel, '支出 · 餐饮');
  assert.equal(byId.get('f-pet').kindLabel, '支出 · 宠物');
  assert.equal(byId.get('f-ref').kindLabel, '退款 · 冲销购物');

  // Verify all 6 supported currencies & fallback
  assert.equal(ledgerMod.resolveCurrency('CNY').symbol, '¥');
  assert.equal(ledgerMod.resolveCurrency('USD').symbol, '$');
  assert.equal(ledgerMod.resolveCurrency('JPY').symbol, 'JP¥');
  assert.equal(ledgerMod.resolveCurrency('EUR').symbol, '€');
  assert.equal(ledgerMod.resolveCurrency('HKD').symbol, 'HK$');
  assert.equal(ledgerMod.resolveCurrency('GBP').symbol, '£');
  assert.equal(ledgerMod.resolveCurrency('UNKNOWN').code, 'CNY');

  // Unknown bill category falls back to 其他 matching Bills.kt
  assert.equal(ledgerMod.resolveBillCategoryLabel('legacy_deleted_cat', false), '其他');
  assert.equal(ledgerMod.resolveBillCategoryLabel('salary', true), '工资');
});

test('buildComparisons covers all 6 horizons and suppresses pct when baseline netWorth <= 0', () => {
  const localTs = (y, m, d, hh = 20) => new Date(y, m - 1, d, hh, 0, 0, 0).getTime();
  const now = localTs(2026, 8, 20, 18);
  const points = [
    ['s-all', localTs(2024, 1, 10), -100000], // negative baseline net worth -> pct must be null
    ['s-year', localTs(2025, 8, 15), 1000000],
    ['s-quarter', localTs(2026, 5, 15), 1200000],
    ['s-month', localTs(2026, 7, 18), 1500000],
    ['s-week', localTs(2026, 8, 12), 1800000],
    ['s-yest', localTs(2026, 8, 19), 1950000],
  ];

  const dash = buildDashboard({
    groups: [
      { id: 'g-cash', name: '现金', isLiability: false, colorIndex: 0, sortOrder: 0 },
      { id: 'g-debt', name: '负债', isLiability: true, colorIndex: 3, sortOrder: 1 },
    ],
    accounts: [
      { id: 'a-c', groupId: 'g-cash', name: '现金卡', kind: 'NORMAL', baselineAt: points[0][1], includeInTotal: true, isDisabled: false },
      { id: 'a-d', groupId: 'g-debt', name: '贷款', kind: 'NORMAL', baselineAt: points[0][1], includeInTotal: true, isDisabled: false },
    ],
    valuations: [
      ...points.map(([sid, at, val]) => (val >= 0
        ? { id: `vc-${sid}`, accountId: 'a-c', at, value: val, snapshotId: sid }
        : { id: `vd-${sid}`, accountId: 'a-d', at, value: val, snapshotId: sid })),
      { id: 'vc-cur', accountId: 'a-c', at: now, value: 2000000 },
      { id: 'vd-cur', accountId: 'a-d', at: now, value: 0 },
    ],
    snapshots: points.map(([id, at]) => ({ id, at })),
    snapshotItems: points.map(([sid, , val]) => ({
      snapshotId: sid,
      accountId: val >= 0 ? 'a-c' : 'a-d',
      valuationId: val >= 0 ? `vc-${sid}` : `vd-${sid}`,
      included: true,
    })),
  }, now);

  assert.deepEqual(
    dash.comparisons.map((c) => c.key),
    ['yesterday', 'week', 'month', 'quarter', 'year', 'all'],
  );
  assert.ok(dash.comparisons.every((c) => c.exact === true));

  const allComp = dash.comparisons.find((c) => c.key === 'all');
  assert.equal(allComp.anchorNetWorth, -100000);
  assert.equal(allComp.delta, 2100000);
  assert.equal(allComp.pct, null);
  assert.equal(allComp.pctFormatted, null);

  assert.equal(ledgerMod.formatSignedRatio(0, 0), '0.0%');
  assert.equal(ledgerMod.formatSignedRatio(0.00004, 4), '+<0.01%');
  assert.equal(ledgerMod.formatSignedRatio(-0.05234, -5234), '-5.23%');
  assert.equal(ledgerMod.formatSignedRatio(0.1864, 18640), '+18.6%');
});
