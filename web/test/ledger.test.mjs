import test from 'node:test';
import assert from 'node:assert/strict';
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
