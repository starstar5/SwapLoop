import { reactive } from 'vue';
import type { AgentLogDto, CategoryDto, ItemDto, MatchDto, OrderDto, TransferDto, UserDto } from '@/api/types';

type Participant = { id: string; name: string; glyph: string; color: string };
export const userById = reactive<Record<string, Participant>>({});
const colors = ['teal', 'blue', 'amber', 'violet', 'slate'];
const windows1252Byte = new Map([
  [0x20ac, 0x80], [0x201a, 0x82], [0x0192, 0x83], [0x201e, 0x84], [0x2026, 0x85], [0x2020, 0x86],
  [0x2021, 0x87], [0x02c6, 0x88], [0x2030, 0x89], [0x0160, 0x8a], [0x2039, 0x8b],
  [0x0152, 0x8c], [0x017d, 0x8e], [0x2018, 0x91], [0x2019, 0x92], [0x201c, 0x93],
  [0x201d, 0x94], [0x2022, 0x95], [0x2013, 0x96], [0x2014, 0x97], [0x02dc, 0x98],
  [0x2122, 0x99], [0x0161, 0x9a], [0x203a, 0x9b], [0x0153, 0x9c], [0x017e, 0x9e],
  [0x0178, 0x9f],
]);

function repairImportedText(value: string) {
  if (/\p{Script=Han}/u.test(value)) return value;

  const bytes: number[] = [];
  for (const character of value) {
    const point = character.codePointAt(0)!;
    const byte = point <= 0xff ? point : windows1252Byte.get(point);
    if (byte === undefined) return value;
    bytes.push(byte);
  }
  try {
    const repaired = new TextDecoder('utf-8', { fatal: true }).decode(new Uint8Array(bytes));
    return repaired;
  } catch {
    return value;
  }
}

function rememberParticipant(id: string, nickname: string) {
  const name = repairImportedText(nickname);
  const color = colors[Number(id.slice(-1)) % colors.length] || 'slate';
  userById[id] = { id, name, glyph: [...name][0] || '同', color };
  return userById[id];
}

export function registerRemoteUser(input: UserDto) {
  return rememberParticipant(input.id, input.nickname);
}

export function serverCategories(items: CategoryDto[]) {
  return items.map((item, index) => ({
    id: 'category-' + item.id,
    remoteId: item.id,
    label: repairImportedText(item.name),
    color: colors[index % colors.length],
  }));
}

export function serverItem(item: ItemDto, image = '', remoteCategories: any[] = []) {
  const itemCategory = remoteCategories.find((category) => category.remoteId === item.categoryId);
  return {
    id: item.id,
    owner: item.ownerId,
    ownerNickname: repairImportedText(item.ownerNickname),
    name: repairImportedText(item.title),
    description: repairImportedText(item.description),
    category: itemCategory?.id || 'category-' + item.categoryId,
    categoryId: item.categoryId,
    wishes: item.wishCategoryIds.map(
      (id) => remoteCategories.find((category) => category.remoteId === id)?.id || id,
    ),
    value: item.valueCents,
    photo: image,
    imageUrls: item.imageUrls,
    imageIds: item.imageUrls.map((address) => address.match(/\/images\/([^/?]+)/)?.[1]).filter(Boolean),
    status: (
      { AVAILABLE: 'available', OFF_SHELF: 'withdrawn', LOCKED: 'locked', EXCHANGED: 'exchanged' } as const
    )[item.status],
    version: item.rowVersion,
    rowVersion: item.rowVersion,
    createdAt: new Date(item.listedAt).getTime(),
  };
}

export function publishRequest(draft: any, remoteCategories: ReturnType<typeof serverCategories>) {
  const ids = new Map(remoteCategories.map((category) => [category.id, category.remoteId]));
  const categoryId = ids.get(draft.category);
  const wishes = new Set<string>(draft.wishes);
  const wishCategoryIds = remoteCategories
    .filter((category) => wishes.has(category.id))
    .map((category) => category.remoteId);
  if (!categoryId || !wishCategoryIds.length || wishCategoryIds.length !== wishes.size) {
    throw new Error('请选择有效的物品类别和心愿类别。');
  }
  return {
    title: draft.name.trim(),
    description: draft.description || '',
    categoryId,
    valueCents: draft.value,
    wishCategoryIds,
  };
}

export function matchPlan(match: MatchDto, itemMap: Map<string, any>, actorId: string) {
  const transfers = match.transfers;
  for (const transfer of transfers) {
    rememberParticipant(transfer.fromUserId, transfer.fromUser);
    rememberParticipant(transfer.toUserId, transfer.toUser);
  }
  const entries = transfers.map((transfer: TransferDto) => {
    const incoming = transfers.find((candidate: TransferDto) => candidate.toUserId === transfer.fromUserId);
    return {
      owner: transfer.fromUserId,
      itemId: transfer.itemId,
      itemName: transfer.itemName,
      ownerName: transfer.fromUser,
      giveToName: transfer.toUser,
      receiveFromName: incoming?.fromUser || '',
      category: itemMap.get(transfer.itemId)?.category,
      value: transfer.valueCents,
      photo: itemMap.get(transfer.itemId)?.photo || '',
      giveTo: transfer.toUserId,
      receiveFrom: incoming?.fromUserId || '',
      receiveId: incoming?.itemId || '',
      receiveName: incoming?.itemName || '',
      receiveValue: incoming?.valueCents || 0,
      receiveCategory: incoming ? itemMap.get(incoming.itemId)?.category || 'other' : 'other',
      gap: 0,
      reply:
        transfer.fromUserId === actorId
          ? ({ WAITING: 'pending', ACCEPTED: 'accept', REJECTED: 'reject' } as const)[match.myDecision]
          : 'not-disclosed',
    };
  });
  return {
    id: match.id,
    key: transfers
      .map((entry) => entry.itemId)
      .sort()
      .join('|'),
    status: ({ PENDING: 'pending', ACCEPTED: 'ordered', REJECTED: 'rejected', EXPIRED: 'expired' } as const)[
      match.status
    ],
    entries,
    createdAt: Date.parse(match.createdAt),
    expiresAt: match.expiresAt,
    acceptedCount: match.acceptedCount,
    memberCount: match.memberCount,
    myDecision: match.myDecision,
    orderId: match.orderId,
  };
}

export function serverOrder(order: OrderDto, plan: any, actorId: string) {
  const completed = order.status === 'COMPLETED';
  return {
    id: order.id,
    planId: order.planId,
    status: completed ? 'completed' : 'handover',
    createdAt: Date.parse(order.createdAt),
    received: completed ? plan.entries.map((entry: any) => entry.owner) : order.myReceived ? [actorId] : [],
    receivedCount: order.receivedCount,
    memberCount: order.memberCount,
    myReceived: order.myReceived,
    meeting: null,
    completedAt: order.completedAt,
  };
}

export function serverLog(log: AgentLogDto, actorId: string) {
  const rules: Record<string, string> = {
    R01: '暂时无解',
    R02: '双人优先',
    R03: '三人循环',
    R04: '同人数择优',
    R05: '暂时无解',
    R06: '等待全员确认',
    R07: '拒绝并重新匹配',
    R08: '超时释放',
    R09: '完成交换',
  };
  const results: Record<string, string> = {
    CREATE_PLAN: '已生成交换方案，等待参与者确认',
    WAIT: '暂未找到合适的交换组合',
    CREATE_ORDER: '全员同意，已生成待交接订单',
    RELEASE: '原方案已结束，物品已释放并重新匹配',
    RECEIVE: '已记录本人确认收货',
    COMPLETE: '全员已收货，交换完成',
    SKIP: log.reason,
  };
  const decisionDetails = log.decision
    ? [
        `决策快照 · 焦点物品 ${log.decision.focusItemId} · 判断依据 ${log.decision.reasonCode}。`,
        `当时候选池 ${log.decision.poolSize} 件，符合条件 ${log.decision.eligible} 件。`,
        `筛选原因：同物主 ${log.decision.sameOwner} 件、心愿不符 ${log.decision.wrongCategory} 件、价差超限 ${log.decision.overBudget} 件。`,
        `当时找到双人环 ${log.decision.pairCount} 个，三人环 ${log.decision.tripleCount === null ? '未搜索' : `${log.decision.tripleCount} 个`}，排除已用环 ${log.decision.excludedCycles} 个。`,
        `本次最大个人价差 ${log.decision.maxGapPct === null ? '未记录' : `${log.decision.maxGapPct.toFixed(2)}%`}，内存搜索 ${log.decision.searchMicros} 微秒。`,
      ]
    : [];
  return {
    id: log.id,
    itemId: log.itemId,
    planId: log.planId || undefined,
    event: log.eventType,
    rule: log.action === 'WAIT' ? '暂时无解' : rules[log.ruleCode] || log.ruleCode,
    result: results[log.action] || log.reason,
    details: [log.reason, `执行动作：${log.action} · ${log.durationMs} ms`, ...decisionDetails],
    decision: log.decision,
    at: Date.parse(log.createdAt),
    actorId,
  };
}
