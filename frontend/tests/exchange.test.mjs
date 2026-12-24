import { after, beforeEach, test } from 'node:test';
import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';
import { createServer } from 'vite';
import { createPinia, setActivePinia } from 'pinia';

// Load the actual TypeScript store without starting an HTTP listener.
const vite = await createServer({
  configFile: false,
  resolve: { alias: { '@': fileURLToPath(new URL('../src', import.meta.url)) } },
  server: { middlewareMode: true, hmr: false, watch: null },
  optimizeDeps: { noDiscovery: true },
});
after(() => vite.close());
const { useExchangeStore, loadPhoto } = await vite.ssrLoadModule('/src/stores/exchange.ts');
const { apiClient } = await vite.ssrLoadModule('/src/api/client.ts');
globalThis.localStorage = { getItem: () => null };
globalThis.window = { setTimeout() {}, clearTimeout() {} };

function plan(id, status = 'ACCEPTED') {
  return {
    id, status, myDecision: status === 'ACCEPTED' ? 'ACCEPTED' : 'WAITING',
    transfers: [
      { fromUserId: '1', fromUser: '小张', toUserId: '2', toUser: '小李', itemId: '11' },
      { fromUserId: '2', fromUser: '小李', toUserId: '1', toUser: '小张', itemId: '12' },
    ],
  };
}
const order = (id) => ({ id, planId: id, status: 'COMPLETED', myReceived: true });
const item = {
  id: '11', ownerId: '1', title: 'Ã©', description: '中文', status: 'AVAILABLE',
  wishCategoryIds: ['1'], imageUrls: ['/api/items/11/images/1', '/api/items/11/images/2'],
};
let store, calls, respond;
beforeEach(() => {
  setActivePinia(createPinia());
  store = useExchangeStore();
  store.setActor({ id: '1' });
  calls = [];
  apiClient.defaults.adapter = async ({ url, params, method }) => {
    calls.push(url);
    const data = await respond(url, params, method);
    return { status: 200, data: data instanceof Blob ? data : { data } };
  };
});
after(() => store.reset());

test('expired and rejected plans never ask for replies, polling only reads matches', async () => {
  respond = () => ({ total: 3, records: ['EXPIRED', 'REJECTED', 'PENDING'].map((s, i) => plan(String(3-i), s)) });
  await store.refreshHistory('plans');
  await store.refreshHistory('plans', 'poll');
  assert.deepEqual(calls, ['/matches', '/matches']);
  assert.deepEqual(store.myPlans.map(p => p.entries[0].reply), ['closed', 'closed', 'pending']);
  assert.equal(store.unreadPlans, 1);
});

test('both histories load past 100, including orders outside the loaded plan page', async () => {
  let total = 105;
  respond = (url, params) => {
    if (url.endsWith('/handover')) return { version: 1 };
    if (url.startsWith('/matches/')) return plan(url.split('/')[2]);
    const start = total - (params.page - 1) * params.size;
    const records = Array.from({ length: Math.min(params.size, start) }, (_, i) =>
      (url === '/matches' ? plan : order)(String(start - i)));
    return { records, total };
  };
  for (const kind of ['orders', 'plans']) {
    await store.refreshHistory(kind);
    for (let i = 0; i < 5; i++) await store.loadMoreHistory(kind);
    assert.equal(store.data[kind].length, 105);
    assert.equal(new Set(store.data[kind].map(r => r.id)).size, 105);
  }
  assert.equal(store.myOrders[104].entries[0].ownerName, '小张');
  calls = [];
  await store.refreshHistory('orders', 'poll');
  assert.deepEqual(calls, ['/orders']);
  total++;
  await store.refreshHistory('plans', 'poll');
  assert.equal(store.myPlans.length, 106);
  assert.equal(store.myPlans[0].id, '106');
});

test('successful replies, receipts and listing changes survive refresh errors', async () => {
  store.data.plans = [{ id: '1' }];
  store.data.orders = [{ id: '1', entries: [{ owner: '1' }], meeting: { version: 2 } }];
  store.data.items = [{ id: '11' }];
  respond = (url, params, method) => {
    if (method === 'get') throw Error('offline');
    if (url.endsWith('/accept')) return plan('1');
    if (url.endsWith('/receive')) return order('1');
    return { ...item, status: 'OFF_SHELF' };
  };
  for (const action of [() => store.reply('1', 'accept'), () => store.confirmReceived('1'), () => store.withdraw('11')]) {
    await action();
    assert.equal(store.notice.type, 'success', store.notice.message);
    assert.match(store.notice.message, /刷新失败/);
  }
  assert.equal(store.data.plans[0].status, 'ordered');
  assert.equal(store.data.orders[0].status, 'completed');
  assert.equal(store.data.orders[0].meeting.version, 2);
  assert.equal(store.data.items[0].status, 'withdrawn');
  respond = () => { throw Error('offline'); };
  await store.reply('1', 'reject');
  assert.equal(store.notice.type, 'error');
});

test('lists fetch no images, details reuse the cover and preserve original text', async () => {
  respond = (url) => {
    if (url === '/items') return { records: [item], total: 1 };
    if (url === '/items/11') return item;
    if (url.includes('/images/')) return new Blob(['image']);
    throw Error(url);
  };
  await store.queryRemoteItems('');
  assert.deepEqual(calls, ['/items', '/items']);
  assert.equal(store.data.items[0].name, 'Ã©');
  const cover = await loadPhoto(item.imageUrls[0]);
  const detail = await store.getItem('11');
  assert.match(cover, /^blob:/);
  assert.equal(detail.photos[0], cover);
  assert.equal(detail.photos.length, 2);
  assert.deepEqual(calls.filter(u => u.includes('/images/')), item.imageUrls.map(url => url.slice(4)));
});

test('polling updates active handovers without refetching completed meetings or unrelated data', async () => {
  respond = (url) => {
    if (url === '/orders') return {
      total: 2, records: [{ ...order('2'), status: 'PENDING_HANDOVER', myReceived: false }, order('1')],
    };
    if (url.endsWith('/handover')) return { version: 1 };
    if (url.startsWith('/matches/')) return plan(url.split('/')[2]);
    throw Error(url);
  };
  await store.refreshHistory('orders');
  calls = [];
  await store.refreshHistory('orders', 'poll');
  assert.deepEqual(calls, ['/orders', '/orders/2/handover']);
  assert.equal(store.myOrders[1].meeting.version, 1);
});

test('a late poll cannot overwrite newer results or repopulate a signed-out session', async () => {
  let release;
  respond = () => new Promise(resolve => { release = resolve; });
  const pending = store.refreshHistory('plans', 'poll');
  const finish = release;
  respond = () => ({ records: [plan('1', 'EXPIRED')], total: 1 });
  await store.refreshHistory('plans');
  finish({ records: [plan('1', 'PENDING')], total: 1 });
  await pending;
  assert.equal(store.myPlans[0].status, 'expired');
  respond = () => new Promise(resolve => { release = resolve; });
  const stale = store.refreshHistory('plans');
  store.reset();
  release({ records: [plan('1')], total: 1 });
  await stale;
  assert.equal(store.data.plans.length, 0);
});

test('category tree resolves legacy leaf IDs and group wishes cover only their own children', async () => {
  const { categoryTree, serverCategories, publishRequest } = await vite.ssrLoadModule('/src/domain/serverAdapter.ts');
  const categories = serverCategories([
    { id: '1', name: '键盘', parentId: '4' }, { id: '4', name: '数码电子', parentId: null },
    { id: '3', name: '球拍', parentId: '9' }, { id: '9', name: '运动户外', parentId: null },
  ]);
  const groups = categoryTree(categories);
  assert.equal(groups.length, 2);
  assert.equal(groups[0].children[0].label, '键盘');
  const draft = { category: 'category-1', name: '键盘', value: 100, wishes: ['category-4', 'category-1', 'category-3'] };
  const request = publishRequest(draft, categories);
  assert.deepEqual(request.wishCategoryIds, ['4', '3']);
  assert.equal(request.categoryId, '1');
  assert.throws(() => publishRequest({ ...draft, category: 'category-4' }, categories));
});

test('wish filter survives pagination for both hall and personal items', async () => {
  const queries = [];
  respond = (_, params) => {
    queries.push(params);
    return { records: [], total: 101, page: params.page };
  };
  await store.queryRemoteItems('', '4', 'wish');
  await store.loadMoreRemoteItems();
  await store.loadMoreRemoteMineItems();
  assert.deepEqual(queries.map(q => [q.scope, q.page]), [['hall', 1], ['mine', 1], ['hall', 2], ['mine', 2]]);
  assert.ok(queries.every(q => q.categoryScope === 'wish' && q.categoryId === '4'));
});
