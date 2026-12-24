export const categories = [
  { id: 'electronics', label: '数码电子', color: 'teal' },
  { id: 'sports', label: '运动户外', color: 'blue' },
  { id: 'books', label: '图书文具', color: 'amber' },
  { id: 'living', label: '生活用品', color: 'green' },
  { id: 'clothing', label: '服饰配件', color: 'violet' },
  { id: 'other', label: '其他闲置', color: 'slate' },
];

export const users = [
  { id: 'zhang', name: '小张', glyph: '张', color: 'teal' },
  { id: 'li', name: '小李', glyph: '李', color: 'blue' },
  { id: 'wang', name: '小王', glyph: '王', color: 'amber' },
  { id: 'chen', name: '小陈', glyph: '陈', color: 'violet' },
];

export const categoryById = Object.fromEntries(categories.map((category) => [category.id, category]));
export const userById = Object.fromEntries(users.map((user) => [user.id, user]));
export const belongingsStatus = { available: '在架', locked: '方案锁定', handover: '待交接', exchanged: '已交换', withdrawn: '已下架' };
export const planStatus = { pending: '待确认', rejected: '已拒绝', ordered: '已生成订单' };
export const itemById = (state, id) => state.items.find((item) => item.id === id);
export const wishLabel = (state, id) => itemById(state, id)?.name ?? categoryById[id]?.label ?? '其他闲置';
export const wishColor = (state, id) => categoryById[itemById(state, id)?.category ?? id]?.color ?? 'slate';

function sampleItem(id, owner, name, category, wish, value, condition, description, photo, createdAt) {
  return { id, owner, name, category, wishes: [wish], value, condition, description, photo, photoSource: 'WordPress Photo Directory', createdAt, version: 1, status: 'available' };
}

export function initialState(now = Date.now()) {
  const minutesAgo = (minutes) => now - minutes * 60_000;
  return {
    mode: 2,
    sequence: 7,
    items: [
      sampleItem('I-1', 'zhang', '机械键盘', 'electronics', 'electronics', 10000, '九成新', '桌面上闲置的机械键盘，按键正常，想换一副蓝牙耳机。', './images/keyboard.jpg', minutesAgo(50)),
      sampleItem('I-2', 'li', '蓝牙耳机', 'electronics', 'sports', 10500, '九成新', '连接稳定，声音正常，平时收在保护盒里。想换一支羽毛球拍。', './images/headphones.jpg', minutesAgo(75)),
      sampleItem('I-3', 'wang', '羽毛球拍', 'sports', 'I-1', 10000, '八成新', '拍框完整，手胶有使用痕迹。想换一把机械键盘。', './images/racket.jpg', minutesAgo(100)),
      sampleItem('I-4', 'chen', '课外读物一套', 'books', 'living', 3800, '九成新', '四本一起换，内页干净。想换宿舍里用得上的日用品。', './images/book.jpg', minutesAgo(160)),
      sampleItem('I-5', 'zhang', '便携数码相机', 'electronics', 'books', 18000, '八成新', '旧款卡片相机，机身小巧，快门正常。想换几本书。', './images/camera.jpg', minutesAgo(230)),
      sampleItem('I-6', 'li', '社团活动帆布袋', 'clothing', 'books', 3200, '几乎全新', '活动领的帆布袋，闲置一只。平时可以装书和上课用品。', './images/bag.jpg', minutesAgo(310)),
    ],
    plans: [],
    orders: [],
    logs: [],
  };
}

const thresholdPasses = (outgoing, incoming) =>
  Math.abs(outgoing.value - incoming.value) * 10 <= Math.max(outgoing.value, incoming.value);

export const valueGap = (outgoing, incoming) =>
  Math.abs(outgoing.value - incoming.value) / Math.max(outgoing.value, incoming.value);

const itemKey = (items) => items.map(({ id, version }) => `${id}:${version}`).sort().join('|');
const oldestFirst = (a, b) => a.createdAt - b.createdAt || a.id.localeCompare(b.id, 'en', { numeric: true });

function enumerate(items, excluded, mode) {
  const incoming = items.map(() => []);
  const edges = items.map(() => new Set());
  const rejectedExamples = [];
  let wishEdges = 0;
  let priceFailures = 0;

  items.forEach((from, index) => {
    items.forEach((to, target) => {
      if (from.owner === to.owner || (!from.wishes.includes(to.category) && !from.wishes.includes(to.id))) return;
      wishEdges++;
      if (!thresholdPasses(from, to)) {
        priceFailures++;
        if (rejectedExamples.length < 4) {
          rejectedExamples.push(`${from.name} → ${to.name} · 价差 ${(valueGap(from, to) * 100).toFixed(2)}%`);
        }
        return;
      }
      incoming[index].push(target);
      edges[index].add(target);
    });
  });

  const counts = { 2: 0, 3: 0, excluded: 0 };
  const examples = [];
  const seen = new Set();
  let best;

  function consider(cycle) {
    const members = cycle.map((index) => items[index]);
    const key = itemKey(members);
    if (seen.has(key)) return;
    seen.add(key);
    if (excluded.has(key)) {
      counts.excluded++;
      return;
    }
    const gap = Math.max(...members.map((item, index) => valueGap(item, members[(index + 1) % members.length])));
    const wait = [...cycle].sort((a, b) => a - b);
    const summary = `${members.map((item) => item.name).join(' → ')} → ${members[0].name} · 最大价差 ${(gap * 100).toFixed(2)}%`;
    counts[members.length]++;
    if (examples.length < 5) examples.push(summary);
    const firstDifferent = wait.findIndex((position, index) => position !== best?.wait[index]);
    const longerWait = firstDifferent >= 0 && wait[firstDifferent] < best?.wait[firstDifferent];
    if (!best || gap < best.gap || (gap === best.gap && longerWait)) {
      best = { members, key, gap, summary, wait };
    }
  }

  for (let first = 0; first < items.length; first++) {
    for (const second of incoming[first]) {
      if (second > first && edges[second].has(first)) consider([first, second]);
    }
  }

  if (!best && mode === 3) {
    for (let first = 0; first < items.length; first++) {
      for (const second of incoming[first]) {
        if (second <= first) continue;
        for (const third of incoming[second]) {
          if (third <= first || items[third].owner === items[first].owner || !edges[third].has(first)) continue;
          consider([first, second, third]);
        }
      }
    }
  }

  return { best, counts, examples, wishEdges, priceFailures, rejectedExamples };
}

function idFor(state, prefix) {
  return `${prefix}-${String(state.sequence++).padStart(3, '0')}`;
}

function record(state, event, rule, result, details, planId, actorId) {
  const personalDetails = actorId && ['暂时无解', '双人优先', '三人循环', '拒绝并重新匹配'].includes(rule)
    ? rule === '暂时无解'
      ? ['已检查与你的在架物品和心愿，目前没有找到合适的交换组合。', '新增物品或修改心愿后，系统会再次尝试匹配。']
      : rule === '拒绝并重新匹配'
        ? ['你参与的原方案已经撤销，相关物品已恢复在架。', '原组合已排除，系统会继续查找适合你的替补方案。']
        : [`已按你的心愿类别及单人 10% 价差上限匹配，生成方案并锁定 ${rule === '双人优先' ? '两' : '三'} 件参与交换的物品。`, '进入方案页面查看属于你的物品流向和确认进度。']
    : details;
  state.logs.unshift({ id: idFor(state, 'D'), at: Date.now(), event, rule, result, details: personalDetails, planId, actorId });
}

function availableItems(state) {
  return state.items.filter((item) => item.status === 'available' && item.value > 0).sort(oldestFirst);
}

function excludedKeys(state) {
  return new Set(state.plans.filter((plan) => plan.status === 'rejected').map((plan) => plan.key));
}

export function runMatching(state, event, referencePlan, actorId) {
  let matched = 0;
  const excluded = excludedKeys(state);
  for (;;) {
    const items = availableItems(state);
    const { best, counts, examples, wishEdges, priceFailures, rejectedExamples } = enumerate(items, excluded, state.mode);
    const details = [
      `扫描 ${items.length} 件在架物品，发现 ${wishEdges} 条心愿关系。`,
      priceFailures ? `${priceFailures} 条关系因单人价差超过 10% 被排除。` : '',
      ...rejectedExamples,
      counts.excluded ? `跳过 ${counts.excluded} 个被拒绝且版本未变的组合。` : '',
      counts[2] ? `合格双人组合 ${counts[2]} 个，优先匹配双人。` : '没有合格的双人组合。',
      state.mode === 3 && !counts[2] ? `合格三人组合 ${counts[3]} 个。` : '',
      state.mode === 2 ? '当前为仅双人模式。' : '',
      ...examples.map((example) => `候选心愿路径 · ${example}`),
    ].filter(Boolean);

    if (!best) {
      if (items.length || !matched) {
        const result = !items.length ? '暂无在架物品可参与匹配' : '未找到合格组合，物品保持在架';
        record(state, event, '暂时无解', result, details, referencePlan, actorId);
      }
      return matched;
    }

    const id = idFor(state, 'P');
    const entries = best.members.map((item, index, members) => {
      const received = members[(index + 1) % members.length];
      const recipient = members[(index + members.length - 1) % members.length];
      return {
        owner: item.owner, itemId: item.id, itemName: item.name, category: item.category, value: item.value, photo: item.photo,
        receiveId: received.id, receiveName: received.name, receiveCategory: received.category, receiveValue: received.value,
        receivePhoto: received.photo, receiveFrom: received.owner, giveTo: recipient.owner,
        gap: valueGap(item, received), reply: 'pending',
      };
    });
    for (const item of best.members) {
      item.status = 'locked';
      item.planId = id;
    }
    state.plans.unshift({ id, key: best.key, status: 'pending', entries, createdAt: Date.now() });
    details.push(`选中 ${best.summary}，锁定 ${best.members.length} 件物品。`);
    if (referencePlan) details.push(`重配来源方案 ${referencePlan}。`);
    const participantOwner = best.members.some((item) => item.owner === actorId) ? actorId : undefined;
    record(state, event, best.members.length === 2 ? '双人优先' : '三人循环', '已发出方案，等待参与者确认', details, id, participantOwner);
    matched++;
  }
}

export function compareModes(state) {
  const items = state.items
    .filter((item) => ['available', 'locked', 'handover'].includes(item.status) && item.value > 0)
    .sort(oldestFirst);
  const excluded = excludedKeys(state);
  return [2, 3].map((mode) => {
    const started = performance.now();
    let remaining = items;
    let total = 0;
    let triples = 0;
    let pairs = 0;
    while (remaining.length > 1) {
      const { best } = enumerate(remaining, excluded, mode);
      if (!best) break;
      const chosen = new Set(best.members.map((item) => item.id));
      remaining = remaining.filter((item) => !chosen.has(item.id));
      total += chosen.size;
      if (chosen.size === 3) triples++;
      else pairs++;
    }
    return { mode, count: items.length, total, triples, pairs, ms: performance.now() - started };
  });
}

function requireActor(owner) {
  if (!userById[owner]) throw new Error('请先登录演示账号。');
}

export function saveItem(state, owner, draft, itemId) {
  requireActor(owner);
  const name = draft.name.trim();
  const wishes = [...new Set(draft.wishes)];
  if (!name || name.length > 36 || !categoryById[draft.category] || !wishes.length || wishes.some((wish) => !categoryById[wish] && !state.items.some((item) => item.id === wish))) {
    throw new Error('请填写有效的物品名称、类别和心愿类别。');
  }
  if (!Number.isInteger(draft.value) || draft.value < 1 || draft.value > 99999999) {
    throw new Error('请填写 0.01 至 999999.99 元之间的估值。');
  }
  const fields = {
    name, category: draft.category, wishes, value: draft.value, condition: draft.condition,
    description: draft.description.trim(), photo: draft.photo,
    photoSource: itemId ? undefined : draft.photo ? '本人上传' : '示例配图',
  };
  if (itemId) {
    const item = state.items.find((entry) => entry.id === itemId && entry.owner === owner);
    if (!item || item.status !== 'available') throw new Error('仅可修改本人当前在架的物品。');
    fields.photoSource = draft.photo === item.photo
      ? item.photoSource ?? '示例配图'
      : draft.photo ? '本人上传' : '示例配图';
    const { wishes: previousWishes, ...otherFields } = fields;
    const modified = Object.entries(otherFields).some(([key, value]) => value !== item[key])
      || previousWishes.length !== item.wishes.length || previousWishes.some((wish) => !item.wishes.includes(wish));
    if (!modified) return '物品信息未改动。';
    Object.assign(item, fields, { version: item.version + 1 });
  } else {
    state.items.unshift({ ...fields, id: idFor(state, 'I'), owner, status: 'available', version: 1, createdAt: Date.now() });
  }
  const count = runMatching(state, `${itemId ? '修改物品或心愿' : '物品发布'} · ${name}`, undefined, owner);
  return count ? `已保存，生成 ${count} 个交换方案。` : itemId ? '物品与心愿已更新。' : '发布成功，物品已在架。';
}

export function withdrawItem(state, owner, id) {
  requireActor(owner);
  const item = state.items.find((entry) => entry.id === id && entry.owner === owner);
  if (!item || item.status !== 'available') throw new Error('仅可下架本人当前在架的物品。');
  item.status = 'withdrawn';
  record(state, '物品下架', '所有者操作', `${item.name} 已下架`, ['物品已移出可交换库存。'], undefined, owner);
  return '物品已下架。';
}

export function relistItem(state, owner, id) {
  requireActor(owner);
  const item = state.items.find((entry) => entry.id === id && entry.owner === owner);
  if (!item || item.status !== 'withdrawn') throw new Error('仅可重新上架本人已下架的物品。');
  item.status = 'available';
  item.createdAt = Date.now();
  item.version += 1;
  const count = runMatching(state, `物品重新上架 · ${item.name}`, undefined, owner);
  return count ? `物品已重新上架，生成 ${count} 个交换方案。` : '物品已重新上架。';
}

export function respond(state, owner, planId, reply) {
  requireActor(owner);
  const plan = state.plans.find((entry) => entry.id === planId);
  const participant = plan?.entries.find((entry) => entry.owner === owner);
  if (!participant) throw new Error('没有找到可操作的方案。');
  if (plan.status === 'ordered' && reply === 'accept') return '该方案已生成订单。';
  if (plan.status !== 'pending') throw new Error('方案已经结束，请刷新查看最新状态。');
  if (participant.reply !== 'pending') throw new Error('你已回复这个方案。');
  const locked = plan.entries.map((entry) => state.items.find((item) => item.id === entry.itemId));
  if (!locked.every((item) => item?.status === 'locked' && item.planId === planId)) {
    throw new Error('方案锁定状态已变化。');
  }
  participant.reply = reply;
  if (reply === 'reject') {
    plan.status = 'rejected';
    for (const item of locked) {
      item.status = 'available';
      delete item.planId;
    }
    record(state, `收到拒绝 · ${userById[owner].name}`, '拒绝并重新匹配', '方案撤销，全部物品释放', [
      `释放 ${locked.map((item) => item.name).join('、')}。`, '原组合按物品编号和版本暂时排除。',
    ], planId, owner);
    const replacement = runMatching(state, '拒绝后重新匹配', planId, owner);
    return replacement ? `方案已撤销，找到 ${replacement} 个新方案。` : '方案已撤销，相关物品恢复在架。';
  }
  const remaining = plan.entries.filter((entry) => entry.reply === 'pending').length;
  if (remaining) {
    record(state, `收到同意 · ${userById[owner].name}`, '等待全员确认', `还需 ${remaining} 人确认`, ['已保存回复，相关物品保持锁定。'], planId, owner);
    return `已同意，还需要 ${remaining} 人确认。`;
  }
  plan.status = 'ordered';
  const id = idFor(state, 'O');
  state.orders.unshift({ id, planId, status: 'handover', createdAt: Date.now(), received: [], meeting: null });
  for (const item of locked) item.status = 'handover';
  record(state, `全员同意 · ${userById[owner].name}`, '生成唯一订单', `${id} 待交接`, ['已核验全部物品仍由本方案锁定。', '等待参与者逐一确认收货。'], planId, owner);
  return '全员已同意，交换订单已生成。';
}

export function updateMeeting(state, owner, orderId, meeting) {
  const { order } = findOrder(state, owner, orderId);
  if (order.status !== 'handover') throw new Error('已完成的订单无法修改交接约定。');
  const place = meeting.place.trim();
  if (!place || !meeting.time || Number.isNaN(new Date(meeting.time).valueOf())) {
    throw new Error('请填写校内公共地点和交接时间。');
  }
  order.meeting = { place, time: meeting.time };
  record(state, `更新交接约定 · ${userById[owner].name}`, '参与者设置交接约定', `${order.id} 已保存交接时间和地点`, [place], order.planId, owner);
  return '交接约定已保存，参与者均可查看。';
}

function findOrder(state, owner, orderId) {
  requireActor(owner);
  const order = state.orders.find((entry) => entry.id === orderId);
  const plan = state.plans.find((entry) => entry.id === order?.planId);
  if (!plan?.entries.some((entry) => entry.owner === owner)) throw new Error('没有找到可操作的订单。');
  return { order, plan };
}

export function receive(state, owner, orderId) {
  const { order, plan } = findOrder(state, owner, orderId);
  if (order.received.includes(owner)) return '你已经确认收货。';
  const locked = plan.entries.map((entry) => state.items.find((item) => item.id === entry.itemId));
  if (order.status !== 'handover' || !locked.every((item) => item?.status === 'handover' && item.planId === plan.id)) {
    throw new Error('订单交接状态已变化。');
  }
  order.received.push(owner);
  const remaining = plan.entries.length - order.received.length;
  if (remaining) {
    record(state, `确认收货 · ${userById[owner].name}`, '等待其他参与者收货', `还需 ${remaining} 人确认收货`, [`订单 ${orderId} 保持待交接。`], plan.id, owner);
    return `已确认收货，还需要 ${remaining} 人确认。`;
  }
  order.status = 'completed';
  order.completedAt = Date.now();
  for (const item of locked) item.status = 'exchanged';
  record(state, '全员确认收货', '完成交换', `${orderId} 已完成`, ['方案内所有物品统一标记为已交换。'], plan.id, owner);
  return '全员已收货，交换完成。';
}
