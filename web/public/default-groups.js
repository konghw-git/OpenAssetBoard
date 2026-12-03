// Shared identities and weak initial version, also used by Android's DefaultAccountGroups.
export const defaultGroups = [
  ['default-cash', '现金账户'], ['default-savings', '储蓄账户'], ['default-virtual', '虚拟账户'],
  ['default-debt', '负债账户'], ['default-investment', '投资账户'],
].map(([id, name], i) => ({ id, name, isLiability: id === 'default-debt', colorIndex: i, sortOrder: i, changedAt: 0, changeId: 'seed' }));

function matches(group, template) {
  return group.name === template.name && (group.isLiability ?? false) === template.isLiability &&
    (group.colorIndex ?? 0) === template.colorIndex && (group.sortOrder ?? 0) === template.sortOrder;
}

export function isInitialDefault(group) {
  return group.changedAt === 0 && group.changeId === 'seed' &&
    defaultGroups.some(template => group.id === template.id && matches(group, template));
}

export function redundantDefaultGroups(groups, accounts) {
  if (groups.length <= defaultGroups.length) return [];
  const slots = defaultGroups.map(template => groups.filter(g => matches(g, template)));
  if (!slots.some(slot => slot.length > 1)) return [];
  const batch = g => JSON.stringify([g.changedAt ?? 0,
    !g.changedAt && g.changeId?.startsWith('legacy:') ? 'legacy:' : (g.changeId ?? '')]);
  const batches = new Map();
  slots.forEach((copies, slot) => {
    for (const group of copies) {
      const key = batch(group);
      if (!batches.has(key)) batches.set(key, Array(defaultGroups.length).fill(0));
      batches.get(key)[slot]++;
    }
  });
  const seedBatches = new Set([...batches].filter(([, counts]) => counts.every(n => n === counts[0])).map(([key]) => key));
  const used = new Set(accounts.map(a => a.groupId));
  const compare = (a, b) => a < b ? -1 : a > b ? 1 : 0;
  return slots.flatMap((copies, slot) => copies
    .filter(g => !used.has(g.id) && seedBatches.has(batch(g)))
    .sort((a, b) => compare(a.id === defaultGroups[slot].id, b.id === defaultGroups[slot].id) ||
      compare(b.changedAt ?? 0, a.changedAt ?? 0) || compare(b.changeId ?? '', a.changeId ?? '') || compare(b.id, a.id))
    .slice(0, copies.length - 1));
}
