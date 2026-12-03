import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import * as D from '../public/domain.js';
import { merge } from '../public/merge.js';
function ledger(){const d=D.empty(),g=D.row('groups',{id:'g'}),a=D.row('accounts',{id:'cash',groupId:'g',baselineAt:0}),b=D.row('accounts',{id:'fund',groupId:'g',baselineAt:0,kind:'INVESTMENT',baselineCost:0});d.groups.push(g);d.accounts.push(a,b);d.valuations.push(D.row('valuations',{accountId:a.id,at:0,value:100000}),D.row('valuations',{accountId:b.id,at:0,value:0}));return d;}
test('money parses decimal cents exactly and rejects unsafe integers',()=>{assert.equal(D.scaled('100.01'),10001);assert.equal(D.scaled('-0.29'),-29);assert.throws(()=>D.scaled('1.001'));assert.throws(()=>D.scaled('900719925474099.00'));assert.equal(D.scaled('120',0),120);});
const contentOnly=(rows)=>rows.map(r=>Object.fromEntries(Object.entries(r).filter(([k])=>!D.STAMP_FIELDS.includes(k))));
test('Android backup fixtures 10–15 load, gain stamps and keep every row',async()=>{for(let i=10;i<=15;i++){const text=await readFile(new URL(`../../app/src/test/resources/backups/format-${i}.json`,import.meta.url),'utf8'),raw=JSON.parse(text),result=D.parseBackup(text);assert.equal(result.formatVersion,17);assert.equal(result.schemaVersion,15);for(const table of D.tables)assert.deepEqual(contentOnly(result[table]??[]),contentOnly(raw[table]??[]),`${i}/${table}`);for(const table of D.tables)for(const row of result[table])assert.ok(Number.isSafeInteger(row.changedAt)&&row.changedAt>=0&&row.changeId,`${i}/${table} stamp`);assert.deepEqual(result.tombstones,raw.tombstones??[]);}});
test('reject future versions, unsafe integers and dangling references',()=>{const d=ledger();assert.throws(()=>D.validate({...d,formatVersion:18}));assert.throws(()=>D.parseBackup(JSON.stringify(d).replace('100000','9007199254740993')));d.accounts[0].groupId='missing';assert.throws(()=>D.validate(d));});
test('valuation anchors include same-instant flows; fees counted once in PnL',()=>{const d=ledger();d.flows.push(D.row('flows',{kind:'BUY',category:null,fromAccountId:'cash',toAccountId:'fund',amount:10000,fee:150,feeOn:'TO',at:1}));assert.equal(D.balance(d,'cash',2),90000);assert.equal(D.balance(d,'fund',2),9850);assert.equal(D.invested(d,d.accounts[1],2),10000);d.valuations.push(D.row('valuations',{accountId:'fund',at:1,value:10000}));assert.equal(D.balance(d,'fund',2),10000);D.validate(d);});
test('redemption can produce negative invested capital with positive profit',()=>{const d=ledger();d.accounts[1].baselineCost=10000;d.valuations[1].value=12000;d.flows.push(D.row('flows',{kind:'SELL',category:null,fromAccountId:'fund',toAccountId:'cash',amount:12000,at:2}));assert.equal(D.balance(d,'fund',3),0);assert.equal(D.invested(d,d.accounts[1],3),-2000);});
test('snapshot trend does not move when later account settings or balances change',()=>{const d=ledger();D.stocktake(d,{cash:120000,fund:30000},10);const before=D.trend(d)[0].value;d.accounts[0].includeInTotal=false;d.valuations.push(D.row('valuations',{accountId:'cash',at:20,value:900000}));assert.equal(D.trend(d)[0].value,before);D.validate(d);});
test('invalid flow at baseline and duplicate stocktake are rejected',()=>{const d=ledger();assert.throws(()=>D.checkFlow(d,D.row('flows',{fromAccountId:'cash',amount:100,at:0})));D.stocktake(d,{},10);assert.throws(()=>D.stocktake(d,{},10));});
const rule={type:'MONTHLY_DAY',interval:1,unit:'DAY',weekdays:[],month:1,day:31,count:null,countBase:0,untilDate:null};
test('recurrence clamps month end, skips missed periods and honours makeup workdays',()=>{assert.equal(D.nextDate(rule,'2026-01-31','2026-02-01'),'2026-02-28');assert.equal(D.nextDate({...rule,type:'DAILY',interval:3},'2026-01-01','2026-01-10'),'2026-01-10');assert.equal(D.nextDate({...rule,type:'WORKDAY'},'2026-01-03','2026-01-03'),'2026-01-04');assert.equal(D.nextDate({...rule,type:'AFTER_COMPLETION',unit:'MONTH'},'2026-01-01','2026-01-31'),'2026-02-28');});
test('repeat completion creates Android-compatible log and undo restores checklist',()=>{const d=D.empty(),t=D.row('todos',{kind:'REPEAT_SOURCE',title:'月末盘点',planDate:'2026-01-31',repeatRule:JSON.stringify(rule)}),c=D.row('checklistItems',{todoId:t.id,text:'准备',done:false});d.todos.push(t);d.checklistItems.push(c);D.completeTodo(d,t.id,new Date('2026-01-31T12:00:00').getTime());D.validate(d);assert.equal(t.planDate,'2026-02-28');const log=d.todos.find(x=>x.kind==='COMPLETION');assert.equal(JSON.parse(log.undoBefore).checklist[c.id],false);D.completeTodo(d,log.id);assert.equal(t.planDate,'2026-01-31');assert.equal(d.todos.length,1);assert.equal(c.done,false);});
test('deleting and restoring a list restores the whole batch',()=>{const d=D.empty(),list=D.row('todoLists'),t=D.row('todos',{title:'任务',listId:list.id});d.todoLists.push(list);d.todos.push(t);D.remove(d,'todoLists',list.id);assert.equal(list.deleteBatch,t.deleteBatch);D.restoreBatch(d,list.deleteBatch);assert.equal(t.deletedAt,null);});
test('ICS uses stable UID, escapes user content and supplies all-day end date',()=>{const text=D.calendarFile([D.row('todos',{id:'abc',title:'a,b;\nc',planDate:'2026-01-01'})]);assert.match(text,/UID:abc@gain/);assert.match(text,/DTEND;VALUE=DATE:20260102/);assert.match(text,/SUMMARY:a\\,b\\;\\nc/);});
test('health validation rejects data Android would reject',()=>{const d=D.empty();d.bodyMeasurements.push(D.row('bodyMeasurements',{weightG:10000}));assert.throws(()=>D.validate(d));});
test('malformed Android entity types and unknown keys are rejected',()=>{const d=ledger();d.accounts[0].includeInTotal='yes';assert.throws(()=>D.validate(d));d.accounts[0].includeInTotal=true;d.accounts[0].webOnly='bad';assert.throws(()=>D.validate(d));});
test('stale text becomes a durable draft without overwriting the winning document',()=>{const d=D.empty(),n=D.row('notes',{body:'remote',bodyRev:2});d.notes.push(n);const result=D.saveDocument(d,{table:'notes',id:n.id,rev:1,created:true,text:'local'});assert.equal(result.conflict,true);assert.equal(d.notes[0].body,'remote');assert.equal(d.noteDrafts[0].text,'local');D.validate(d);});
test('seeded groups mirror Android defaults and never duplicate',()=>{const d=D.empty();D.seedDefaultGroups(d);assert.deepEqual(d.groups.map(g=>[g.name,g.isLiability,g.colorIndex]),[['现金账户',false,0],['储蓄账户',false,1],['虚拟账户',false,2],['负债账户',true,3],['投资账户',false,4]]);D.validate(d);D.seedDefaultGroups(d);assert.equal(d.groups.length,5);});

test('an independent initialization preserves an older rename and deletion on merge', async () => {
  const a = D.empty(), b = D.empty();
  D.seedDefaultGroups(a);
  D.stampChanges(D.empty(), a, 10, 'seed-a');
  const before = structuredClone(a);
  a.groups[0].name = '钱包';
  a.groups.splice(1, 1);
  D.stampChanges(before, a, 20, 'edit');

  D.seedDefaultGroups(b);
  D.stampChanges(D.empty(), b, 30, 'seed-b');
  const { data } = await merge(a, b);
  assert.deepEqual(D.sorted(data.groups).map(g => g.name), ['钱包', '虚拟账户', '负债账户', '投资账户']);
});

test('invalid yearly dates cannot be synced and an ended repeat cannot be completed twice', () => {
  assert.throws(() => D.checkRule({...rule, type:'YEARLY', month:2, day:30}));
  const d = D.empty();
  const source = D.row('todos', {title:'结束', kind:'REPEAT_SOURCE', planDate:'2026-12-03', repeatRule:JSON.stringify({...rule, count:1})});
  d.todos.push(source);
  D.completeTodo(d, source.id);
  assert.throws(() => D.completeTodo(d, source.id));
  assert.equal(d.todos.length, 2);
});

test('seeding after a replace beats older unseen default group edits', async () => {
  const remote = D.empty();
  D.seedDefaultGroups(remote);
  Object.assign(remote.groups[0], {name:'旧名称', changedAt:10, changeId:'old'});
  const reset = D.replaceData(D.empty(), D.empty(), 20, 'reset');
  const next = structuredClone(reset);
  D.seedDefaultGroups(next);
  D.stampChanges(reset, next, 30, 'recreate');
  const {data} = await merge(next, remote);
  assert.equal(data.groups.find(g => g.id === remote.groups[0].id).name, '现金账户');
  const nonempty = D.empty();
  nonempty.groups.push(D.row('groups', {name:'我的分组'}));
  const restored = D.replaceData(nonempty, nonempty, 40, 'restore');
  assert.deepEqual(restored.tombstones.filter(t => t.table === 'groups'), []);
});

test('food served by portion follows the same bounds as an Android restore', () => {
  const d = D.empty(), food = D.row('foodEntries', {per:2, amount:3, unit:'SERVING', energyCal:2000});
  d.foodEntries.push(food);
  D.validate(d);
  for (const values of [{per:1}, {amount:199}, {energyCal:20000000}, {proteinMg:5000000}, {name:'餐'.repeat(41)}]) {
    assert.throws(() => D.validate({...d, foodEntries:[{...food,...values}]}));
  }
});

test('Android-incompatible module records are rejected before uploading', () => {
  const invalid = [
    ['noteTopics', [D.row('noteTopics', {name:' A'}), D.row('noteTopics', {name:'a '})]],
    ['weeklyReviews', [D.row('weeklyReviews', {weekStart:'2026-12-03'})]],
    ['countdowns', [D.row('countdowns', {title:' '})]],
    ['habits', [{...D.defaultHabits[0], addedOn:'2026-12-03', removedOn:'2026-12-02', changedAt:1, changeId:'a'}, {...D.defaultHabits[1], changedAt:1, changeId:'b'}]],
  ];
  for (const [table, rows] of invalid) assert.throws(() => D.validate({...D.empty(), [table]:rows}), undefined, table);
});

test('editing a debt preserves the original valuation and exact opening instant', () => {
  const d = D.empty();
  D.seedDefaultGroups(d);
  const at = 1000123, account = D.row('accounts', {groupId:d.groups[3].id, baselineAt:at, kind:'INVESTMENT'});
  D.saveAccount(d, account, 10000, 9000);
  const original = structuredClone(d.valuations);
  const unchanged = D.formInstant(D.dateTimeInput(at), at);
  D.saveAccount(d, {...d.accounts[0], name:'改名', baselineAt:unchanged}, D.accountAmount(original[0].value,true), 9000);
  assert.deepEqual(d.valuations, original);
  assert.equal(d.accounts[0].baselineCost, -9000);
  assert.equal(D.accountAmount(12345,true), -12345);
  assert.throws(() => D.saveAccount(d, {...d.accounts[0], groupId:d.groups[0].id}, 10000, 9000));
});

test('new to-do sort orders fit Android Int fields even at the limit', () => {
  for (const [order, expected] of [[-1, 0], [12, 13], [2147483647, 2147483647]]) {
    const d = D.empty();
    d.todos.push(D.row('todos', {sortOrder:order}));
    d.todos.push(D.row('todos', {sortOrder:D.nextTodoOrder(d.todos)}));
    D.validate(d);
    assert.equal(d.todos[1].sortOrder, expected);
  }
});

test('cascade account deletion preserves counterpart balances, investment cost and sync validity', async () => {
  const d = ledger();
  d.flows.push(
    D.row('flows', { kind: 'BUY', category: null, fromAccountId: 'cash', toAccountId: 'fund', amount: 10000, fee: 150, feeOn: 'TO', at: 2 }),
    D.row('flows', { kind: 'EXPENSE', category: 'food', fromAccountId: 'cash', toAccountId: null, amount: 500, fee: 0, feeOn: 'FROM', at: 3 }),
    D.row('flows', { kind: 'SELL', category: null, fromAccountId: 'fund', toAccountId: 'cash', amount: 3000, fee: 50, feeOn: 'FROM', at: 4 }),
  );
  D.stocktake(d, { cash: 92500, fund: 7500 }, 10);
  D.stampChanges(D.empty(), d, 20, 'init');

  const fundBefore = D.balance(d, 'fund', 50);
  const investedBefore = D.invested(d, d.accounts.find(a => a.id === 'fund'), 50);

  const beforeDelete = structuredClone(d);
  D.deleteAccountCascade(d, 'cash');
  D.stampChanges(beforeDelete, d, 30, 'del-cash');
  D.validate(d);

  assert.deepEqual(d.accounts.map(a => a.id), ['fund']);
  assert.equal(D.balance(d, 'fund', 50), fundBefore);
  assert.equal(D.invested(d, d.accounts[0], 50), investedBefore);
  assert.equal(d.snapshots.length, 1);

  const { data: merged } = await merge(d, beforeDelete);
  D.validate(merged);
  assert.deepEqual(merged.accounts.map(a => a.id), ['fund']);
  assert.equal(D.balance(merged, 'fund', 50), fundBefore);
});
