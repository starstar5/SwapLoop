import { defineStore } from 'pinia';
import type { ItemDto, OrderDto, PageDto } from '@/api/types';
import * as itemApi from '@/api/items';
import * as matchApi from '@/api/matches';
import * as orderApi from '@/api/orders';
import * as decisionApi from '@/api/decisions';
import * as socialApi from '@/api/social';
import {
  userById,
  matchPlan,
  publishRequest,
  registerRemoteUser,
  serverCategories,
  serverItem,
  serverLog,
  serverOrder,
} from '@/domain/serverAdapter';

const serverImageCache = new Map<string, string>();

function emptyState() {
  return { sequence: 0, items: [] as any[], plans: [] as any[], orders: [] as any[], logs: [] as any[] };
}

type HistoryKind = 'plans' | 'orders';
const pageSize = 20;

function historyState() {
  return { page: 0, total: 0, loading: false, revision: 0 };
}

// Refresh only pages that can change during polling. Manual refresh reconciles all loaded pages.
async function historyPages<T>(
  list: (page: number, size: number) => Promise<PageDto<T>>,
  requested: number[],
  lastPage: number,
  previousTotal: number,
) {
  const results = await Promise.all(requested.map((page) => list(page, pageSize)));
  const total = results[0].total;
  // Inserts can shift every page boundary. Reconcile missing pages once, without retry loops.
  if (total !== previousTotal && requested.length < lastPage) {
    const missing = Array.from({ length: lastPage }, (_, i) => i + 1).filter((p) => !requested.includes(p));
    results.push(...await Promise.all(missing.map((page) => list(page, pageSize))));
  }
  return { total, records: results.flatMap((result) => result.records) };
}

export async function loadPhoto(address: string) {
  const match = address.match(/^\/api\/items\/(\d+)\/images\/(\d+)$/);
  if (!match) return '';
  const key = match[1] + ':' + match[2];
  try {
    const cached = serverImageCache.get(key);
    if (cached) return cached;
    const blob = await itemApi.readImage(match[1], match[2]);
    if (!serverImageCache.has(key)) serverImageCache.set(key, URL.createObjectURL(blob));
    return serverImageCache.get(key)!;
  } catch {
    return '';
  }
}

async function loadGallery(entry: ItemDto, categories: any[]) {
  const photos = await Promise.all(entry.imageUrls.map(loadPhoto));
  return { ...serverItem(entry, photos[0] || '', categories), photos };
}

export const useExchangeStore = defineStore('exchange', {
  state: () => ({
    data: emptyState(),
    history: { plans: historyState(), orders: historyState() },
    hallIds: new Set<string>(),
    remoteItemsPage: 1,
    remoteItemsTotal: 0,
    remoteItemsPageSize: 20,
    remoteMinePage: 1,
    remoteMineTotal: 0,
    remoteItemKeyword: '',
    remoteItemCategoryId: '',
    remoteCategoryScope: 'item' as 'item' | 'wish',
    remoteItemQuerySequence: 0,
    remoteLogsPage: 1,
    remoteLogsTotal: 0,
    remoteLogsLoading: false,
    remoteItemsLoading: false,
    actorId: '',
    remoteCategories: [] as any[],
    remoteProfile: null as any,
    remoteInbox: { records: [], unreadCount: 0, total: 0, page: 1, size: 20 } as any,
    notice: null as null | { message: string; type: 'success' | 'error' },
    noticeTimer: 0,
  }),
  getters: {
    myItems(): any[] {
      return this.data.items.filter((item: any) => item.owner === this.actorId);
    },
    myPlans(): any[] {
      return this.data.plans.filter((plan: any) =>
        plan.entries.some((entry: any) => entry.owner === this.actorId),
      );
    },
    myOrders(): any[] {
      return this.data.orders.filter((order) => order.entries.some((entry: any) => entry.owner === this.actorId));
    },
    myLogs(): any[] {
      return this.data.logs.filter((log: any) => log.actorId === this.actorId);
    },
    unreadPlans(): number {
      return this.myPlans.filter(
        (plan: any) =>
          plan.status === 'pending' &&
          plan.entries.some((entry: any) => entry.owner === this.actorId && entry.reply === 'pending'),
      ).length;
    },
    canLoadMoreRemoteItems(): boolean {
      return this.remoteItemsPage * this.remoteItemsPageSize < this.remoteItemsTotal;
    },
    canLoadMoreRemoteLogs(): boolean {
      return this.remoteLogsPage * 20 < this.remoteLogsTotal;
    },
  },
  actions: {
    setActor(account: { id: string }) {
      this.actorId = account.id;
    },
    async mapOrders(records: OrderDto[], plans: any[], items: Map<string, any>) {
      const known = new Map(plans.map((plan) => [plan.id, plan]));
      const previous = new Map(this.data.orders.map((order) => [order.id, order]));
      const actor = this.actorId;
      return Promise.all(records.map(async (entry) => {
        const old = previous.get(entry.id);
        let plan = known.get(entry.planId);
        if (!plan || plan.status !== 'ordered') {
          plan = old || matchPlan(await matchApi.detail(entry.planId), items, actor);
        }
        const meeting = old?.status === 'completed' && old.meeting
          ? old.meeting
          : await socialApi.handover(entry.id).catch(() => old?.meeting ?? null);
        return { ...serverOrder(entry, plan, actor), meeting };
      }));
    },
    async refreshHistory(kind: HistoryKind, mode: 'refresh' | 'more' | 'poll' = 'refresh') {
      const state = this.history[kind];
      if (!this.actorId || (state.loading && mode !== 'refresh')) return;
      const more = mode === 'more';
      if (more && state.page * pageSize >= state.total) return;
      const revision = ++state.revision;
      state.loading = true;
      const current = this.data[kind];
      const active = kind === 'plans' ? 'pending' : 'handover';
      const pages = more ? [state.page + 1] : Array.from({ length: state.page || 1 }, (_, i) => i + 1);
      const requested = mode === 'poll' ? pages.filter((page) => page === 1 ||
        current.slice((page - 1) * pageSize, page * pageSize).some((row) => row.status === active)) : pages;
      const lastPage = pages[pages.length - 1];
      const valid = () => state === this.history[kind] && revision === state.revision;
      try {
        const items = new Map(this.data.items.map((item) => [item.id, item]));
        let rows: any[];
        let total: number;
        if (kind === 'plans') {
          const result = await historyPages(matchApi.list, requested, lastPage, state.total);
          if (!valid()) return;
          total = result.total;
          rows = result.records.map((dto) => matchPlan(dto, items, this.actorId));
        } else {
          const result = await historyPages(orderApi.list, requested, lastPage, state.total);
          if (!valid()) return;
          total = result.total;
          rows = await this.mapOrders(result.records, this.data.plans, items);
        }
        if (!valid()) return;
        const replace = mode === 'refresh' || total !== state.total;
        const merged = new Map((replace ? [] : current).map((row) => [row.id, row]));
        for (const row of rows) merged.set(row.id, row);
        this.data[kind] = [...merged.values()].sort((a, b) =>
          b.id.length - a.id.length || b.id.localeCompare(a.id),
        );
        state.total = total;
        state.page = lastPage;
      } finally {
        if (valid()) state.loading = false;
      }
    },
    async loadMoreHistory(kind: HistoryKind) {
      try {
        await this.refreshHistory(kind, 'more');
      } catch {
        this.tell('暂时无法加载更多记录，请重试。', 'error');
      }
    },
    async loadRemote() {
      if (!this.actorId) return;
      const querySequence = ++this.remoteItemQuerySequence;
      this.remoteItemsLoading = false;
      const keyword = this.remoteItemKeyword;
      const categoryId = this.remoteItemCategoryId;
      const [categoryPage, hall, mine, matches, orders, logs, profile, inbox] = await Promise.all([
        itemApi.listCategories(),
        itemApi.list({
          scope: 'hall',
          keyword: keyword || undefined,
          categoryId: categoryId || undefined,
          categoryScope: this.remoteCategoryScope,
          page: 1,
          size: this.remoteItemsPageSize,
        }),
        itemApi.list({
          scope: 'mine',
          keyword: keyword || undefined,
          categoryId: categoryId || undefined,
          categoryScope: this.remoteCategoryScope,
          page: 1,
          size: 100,
        }),
        matchApi.list(),
        orderApi.list(),
        decisionApi.list(),
        socialApi.profile(),
        socialApi.inbox(),
      ]);
      if (querySequence !== this.remoteItemQuerySequence) return;
      this.remoteCategories = serverCategories(categoryPage);
      this.remoteProfile = profile;
      this.remoteInbox = inbox;
      this.remoteLogsPage = logs.page;
      this.remoteLogsTotal = logs.total;
      this.remoteItemsPage = 1;
      this.remoteItemsTotal = hall.total;
      this.remoteMinePage = 1;
      this.remoteMineTotal = mine.total;
      const remoteItems = [
        ...new Map([...hall.records, ...mine.records].map((entry) => [entry.id, entry])).values(),
      ];
      const items = remoteItems.map((entry) => serverItem(entry, '', this.remoteCategories));
      if (querySequence !== this.remoteItemQuerySequence) return;
      const itemMap = new Map(items.map((entry) => [entry.id, entry]));
      const plans = matches.records.map((entry) => matchPlan(entry, itemMap, this.actorId));
      const mappedOrders = await this.mapOrders(orders.records, plans, itemMap);
      if (querySequence !== this.remoteItemQuerySequence) return;
      registerRemoteUser(profile);
      this.hallIds = new Set(hall.records.map((item) => item.id));
      this.history.plans = { ...historyState(), page: matches.page, total: matches.total };
      this.history.orders = { ...historyState(), page: orders.page, total: orders.total };
      this.data = {
        sequence: this.data.sequence,
        items,
        plans,
        orders: mappedOrders,
        logs: logs.records.map((entry) => serverLog(entry, this.actorId)),
      };
    },
    async loadMoreRemoteItems() {
      if (!this.canLoadMoreRemoteItems || this.remoteItemsLoading) return false;
      const querySequence = this.remoteItemQuerySequence;
      this.remoteItemsLoading = true;
      try {
        const page = this.remoteItemsPage + 1;
        const hall = await itemApi.list({
          scope: 'hall',
          keyword: this.remoteItemKeyword || undefined,
          categoryId: this.remoteItemCategoryId || undefined,
          categoryScope: this.remoteCategoryScope,
          page,
          size: this.remoteItemsPageSize,
        });
        const incoming = hall.records.map((entry) => serverItem(entry, '', this.remoteCategories));
        if (querySequence !== this.remoteItemQuerySequence) return false;
        const known = new Set(this.data.items.map((item: any) => item.id));
        this.data.items = [...this.data.items, ...incoming.filter((item: any) => !known.has(item.id))];
        for (const item of incoming) this.hallIds.add(item.id);
        this.remoteItemsPage = page;
        this.remoteItemsTotal = hall.total;
        return true;
      } catch (error: any) {
        this.tell(error?.response?.data?.message || '无法加载更多物品，请检查网络连接后重试。', 'error');
        return false;
      } finally {
        if (querySequence === this.remoteItemQuerySequence) this.remoteItemsLoading = false;
      }
    },
    async queryRemoteItems(keyword: string, categoryId = '', scope: 'item' | 'wish' = 'item') {
      const sequence = ++this.remoteItemQuerySequence;
      this.remoteItemKeyword = keyword.trim().slice(0, 80);
      this.remoteItemCategoryId = categoryId;
      this.remoteCategoryScope = scope;
      this.remoteItemsLoading = true;
      try {
        const [page, mine] = await Promise.all([
          itemApi.list({
            scope: 'hall',
            keyword: this.remoteItemKeyword || undefined,
            categoryId: categoryId || undefined,
            categoryScope: this.remoteCategoryScope,
            page: 1,
            size: this.remoteItemsPageSize,
          }),
          itemApi.list({
            scope: 'mine',
            keyword: this.remoteItemKeyword || undefined,
            categoryId: categoryId || undefined,
            categoryScope: this.remoteCategoryScope,
            page: 1,
            size: 100,
          }),
        ]);
        const records = [
          ...new Map([...page.records, ...mine.records].map((entry: any) => [entry.id, entry])).values(),
        ];
        const items = records.map((entry) => serverItem(entry, '', this.remoteCategories));
        if (sequence !== this.remoteItemQuerySequence) return;
        this.hallIds = new Set(page.records.map((item) => item.id));
        this.data.items = items;
        this.remoteItemsPage = 1;
        this.remoteItemsTotal = page.total;
        this.remoteMinePage = 1;
        this.remoteMineTotal = mine.total;
      } catch (error: any) {
        if (sequence === this.remoteItemQuerySequence)
          this.tell(error?.response?.data?.message || '搜索物品失败，请稍后重试。', 'error');
      } finally {
        if (sequence === this.remoteItemQuerySequence) this.remoteItemsLoading = false;
      }
    },
    async loadMoreRemoteMineItems() {
      if (this.remoteMinePage * 100 >= this.remoteMineTotal || this.remoteItemsLoading) return;
      const querySequence = this.remoteItemQuerySequence;
      this.remoteItemsLoading = true;
      try {
        const pageNumber = this.remoteMinePage + 1;
        const page = await itemApi.list({
          scope: 'mine',
          keyword: this.remoteItemKeyword || undefined,
          categoryId: this.remoteItemCategoryId || undefined,
          categoryScope: this.remoteCategoryScope,
          page: pageNumber,
          size: 100,
        });
        const incoming = page.records.map((entry) => serverItem(entry, '', this.remoteCategories));
        if (querySequence !== this.remoteItemQuerySequence) return;
        const known = new Set(this.data.items.map((entry: any) => entry.id));
        this.data.items.push(...incoming.filter((entry: any) => !known.has(entry.id)));
        this.remoteMinePage = pageNumber;
        this.remoteMineTotal = page.total;
      } catch (error: any) {
        this.tell(error?.response?.data?.message || '更多个人物品暂时无法加载。', 'error');
      } finally {
        if (querySequence === this.remoteItemQuerySequence) this.remoteItemsLoading = false;
      }
    },
    async loadMoreRemoteLogs() {
      if (!this.canLoadMoreRemoteLogs || this.remoteLogsLoading) return;
      this.remoteLogsLoading = true;
      try {
        const page = await decisionApi.list({ page: this.remoteLogsPage + 1, size: 20 });
        const known = new Set(this.data.logs.map((entry: any) => entry.id));
        this.data.logs.push(
          ...page.records.filter((entry) => !known.has(entry.id)).map((entry) => serverLog(entry, this.actorId)),
        );
        this.remoteLogsPage = page.page;
        this.remoteLogsTotal = page.total;
      } catch (error: any) {
        this.tell(error?.response?.data?.message || '更多决策记录暂时无法加载。', 'error');
      } finally {
        this.remoteLogsLoading = false;
      }
    },
    tell(message: string, type: 'success' | 'error' = 'success') {
      window.clearTimeout(this.noticeTimer);
      this.notice = { message, type };
      this.noticeTimer = window.setTimeout(() => {
        this.notice = null;
      }, 3300);
    },
    async getItem(id: string) {
      try {
        return await loadGallery(await itemApi.detail(id), this.remoteCategories);
      } catch (error: any) {
        this.tell(error.response?.data?.message || '无法读取这件物品，请刷新后重试。', 'error');
        return null;
      }
    },
    async addWishCategory(itemId: string, rowVersion: number, categoryId: string) {
      const category = this.remoteCategories.find(c => c.remoteId === categoryId);
      if (!category) throw new Error('类别已变化，请重新获取建议。');
      const item = await itemApi.detail(itemId);
      if (item.ownerId !== this.actorId || item.status !== 'AVAILABLE' || item.rowVersion !== rowVersion) {
        await this.loadRemote().catch(() => undefined);
        throw new Error('物品已变化，请关闭弹窗后重新获取建议。');
      }
      const parentId = this.remoteCategories.find(c => c.id === category.parentId)?.remoteId;
      if (item.wishCategoryIds.includes(categoryId) || (parentId && item.wishCategoryIds.includes(parentId))) {
        throw new Error('已有心愿包含这个类别，无需重复添加。');
      }
      try {
        await itemApi.update(itemId, rowVersion, { wishCategoryIds: [...item.wishCategoryIds, categoryId] });
      } catch (error: any) {
        if (error.response?.status === 409) await this.loadRemote().catch(() => undefined);
        throw error;
      }
      await this.afterSave('已将「' + category.label + '」加入心愿，系统会重新匹配。');
    },
    async publish(draft: any, itemId?: string) {
      try {
        const request = publishRequest(draft, this.remoteCategories);
        let result = itemId
          ? await itemApi.update(itemId, draft.rowVersion, request)
          : await itemApi.publish(request);
        let warning = '';
        let uploaded = 0;
        for (const image of draft.photos) {
          try {
            result = await itemApi.uploadImage(result.id, result.rowVersion, image);
            uploaded++;
          } catch (error: any) {
            warning =
              '物品已保存，已上传 ' +
              uploaded +
              '/' +
              draft.photos.length +
              ' 张。' +
              (error.response?.data?.message || '请稍后补传。');
            break;
          }
        }
        if (warning) {
          await this.loadRemote().catch(() => undefined);
          this.tell(warning, 'error');
        } else {
          await this.afterSave(itemId ? '物品信息已更新。' : '发布成功，系统会按心愿自动匹配。');
        }
        return true;
      } catch (error: any) {
        if (error.response?.status === 409) await this.loadRemote().catch(() => undefined);
        this.tell(error.response?.data?.message || error.message || '未能保存，请检查连接。', 'error');
        return false;
      }
    },
    async afterSave(message: string, kind?: HistoryKind) {
      const actor = this.actorId;
      try {
        if (kind) await this.refreshHistory(kind);
        else await this.loadRemote();
      } catch {
        message += ' 刷新失败，请稍后刷新查看最新状态。';
      }
      if (actor === this.actorId) this.tell(message);
    },
    async withdraw(id: string) {
      try {
        const item = this.data.items.find((entry: any) => entry.id === id);
        if (!item) throw new Error('找不到这件物品，请刷新列表。');
        const saved = await itemApi.setListingStatus(id, item.rowVersion, 'OFF_SHELF');
        Object.assign(item, serverItem(saved, item.photo, this.remoteCategories));
        await this.afterSave('物品已下架，可随时重新上架。');
      } catch (error: any) {
        if (error.response?.status === 409) await this.loadRemote().catch(() => undefined);
        this.tell(error?.response?.data?.message || error.message || '下架失败，请刷新后重试。', 'error');
      }
    },
    async relist(id: string) {
      try {
        const item = this.data.items.find((entry: any) => entry.id === id);
        if (!item) throw new Error('找不到这件物品，请刷新列表。');
        const saved = await itemApi.setListingStatus(id, item.rowVersion, 'AVAILABLE');
        Object.assign(item, serverItem(saved, item.photo, this.remoteCategories));
        await this.afterSave('物品已重新上架，系统会按心愿重新匹配。');
      } catch (error: any) {
        if (error.response?.status === 409) await this.loadRemote().catch(() => undefined);
        this.tell(error?.response?.data?.message || error.message || '重新上架失败，请刷新后重试。', 'error');
      }
    },
    async saveProfile(nickname: string, bio: string) {
      try {
        this.remoteProfile = await socialApi.updateProfile(nickname, bio);
        registerRemoteUser({
          id: this.remoteProfile.id,
          username: this.remoteProfile.username,
          nickname: this.remoteProfile.nickname,
        });
        this.tell('个人资料已更新。');
        return true;
      } catch (error: any) {
        this.tell(error?.response?.data?.message || error.message || '资料保存失败。', 'error');
        return false;
      }
    },
    async markNotificationRead(id: string) {
      try {
        await socialApi.markRead(id);
        const message = this.remoteInbox.records.find((entry: any) => entry.id === id);
        if (message && !message.readAt) {
          message.readAt = new Date().toISOString();
          this.remoteInbox.unreadCount = Math.max(0, this.remoteInbox.unreadCount - 1);
        }
      } catch (error: any) {
        this.tell(error?.response?.data?.message || '消息状态更新失败。', 'error');
      }
    },
    async setMeeting(orderId: string, form: { place: string; time: string; meeting: { version: number } }) {
      try {
        const current = this.data.orders.find((entry: any) => entry.id === orderId)?.meeting;
        if (!current) throw new Error('交接安排尚未加载，请刷新订单。');
        const updated = await socialApi.proposeHandover(
          orderId,
          form.meeting.version,
          new Date(form.time).toISOString(),
          form.place.trim(),
        );
        this.history.orders.revision++;
        this.history.orders.loading = false;
        const order = this.data.orders.find((entry: any) => entry.id === orderId);
        if (order) order.meeting = updated;
        this.tell('交接时间与地点已更新，其他参与者可以确认安排。');
        return true;
      } catch (error: any) {
        await this.refreshHistory('orders').catch(() => undefined);
        this.tell(error?.response?.data?.message || error.message || '交接安排保存失败。', 'error');
        return false;
      }
    },
    async acceptMeeting(orderId: string) {
      const order = this.data.orders.find((entry: any) => entry.id === orderId);
      try {
        if (!order?.meeting?.version) throw new Error('对方尚未提出交接安排。');
        const meeting = await socialApi.acceptHandover(orderId, order.meeting.version);
        this.history.orders.revision++;
        this.history.orders.loading = false;
        const latest = this.data.orders.find((entry) => entry.id === orderId);
        if (latest) latest.meeting = meeting;
        this.tell('已确认交接时间与地点。');
      } catch (error: any) {
        await this.refreshHistory('orders').catch(() => undefined);
        this.tell(error?.response?.data?.message || error.message || '确认交接安排失败。', 'error');
      }
    },
    async changeImage(editor: any, imageId: string, index: number, offset?: number) {
      const { id, rowVersion } = editor;
      try {
        const order = [...editor.imageIds];
        let result: ItemDto;
        if (offset === undefined) {
          result = await itemApi.deleteImage(id, imageId, rowVersion);
          const key = id + ':' + imageId;
          const url = serverImageCache.get(key);
          if (url) URL.revokeObjectURL(url);
          serverImageCache.delete(key);
        } else {
          const destination = index + offset;
          if (destination < 0 || destination >= order.length) return;
          [order[index], order[destination]] = [order[destination], order[index]];
          result = await itemApi.arrangeImages(id, rowVersion, order);
        }
        const updated = await loadGallery(result, this.remoteCategories);
        const current = this.data.items.find((item) => item.id === id);
        if (current) Object.assign(current, updated);
        this.tell(offset === undefined ? '照片已删除。' : '照片顺序已更新。');
        return updated;
      } catch (error: any) {
        await this.loadRemote().catch(() => undefined);
        this.tell(error.response?.data?.message || '照片更新失败，请重新打开物品。', 'error');
      }
    },
    async reply(planId: string, decision: string) {
      try {
        const saved = decision === 'accept' ? await matchApi.accept(planId) : await matchApi.reject(planId);
        const plan = this.data.plans.find((row) => row.id === planId);
        if (plan) {
          const items = new Map(this.data.items.map((item) => [item.id, item]));
          Object.assign(plan, matchPlan(saved, items, this.actorId));
        }
        await this.afterSave(decision === 'accept' ? '你的方案确认已送出。' : '你已拒绝方案，系统会重新匹配。', 'plans');
      } catch (error: any) {
        await this.refreshHistory('plans').catch(() => undefined);
        this.tell(error?.response?.data?.message || error.message || '回复失败，请刷新方案。', 'error');
      }
    },
    async confirmReceived(orderId: string) {
      try {
        const saved = await orderApi.receive(orderId);
        const order = this.data.orders.find((row) => row.id === orderId);
        if (order) Object.assign(order, serverOrder(saved, order, this.actorId), { meeting: order.meeting });
        await this.afterSave('已记录本人收货状态。', 'orders');
      } catch (error: any) {
        await this.refreshHistory('orders').catch(() => undefined);
        this.tell(error?.response?.data?.message || error.message || '收货确认失败，请刷新订单。', 'error');
      }
    },
    reset() {
      this.remoteItemQuerySequence++;
      this.remoteItemsLoading = this.remoteLogsLoading = false;
      window.clearTimeout(this.noticeTimer);
      this.notice = null;
      for (const id of Object.keys(userById)) delete userById[id];
      serverImageCache.forEach((url) => URL.revokeObjectURL(url));
      serverImageCache.clear();
      this.data = emptyState();
      this.history = { plans: historyState(), orders: historyState() };
      this.hallIds.clear();
      this.remoteItemsPage = 1;
      this.remoteItemsTotal = 0;
      this.remoteMinePage = 1;
      this.remoteMineTotal = 0;
      this.remoteLogsPage = 1;
      this.remoteLogsTotal = 0;
      this.remoteProfile = null;
      this.remoteInbox = { records: [], unreadCount: 0, total: 0, page: 1, size: 20 };
      this.actorId = '';
      this.remoteCategories = [];
      this.remoteItemKeyword = '';
      this.remoteItemCategoryId = '';
      this.remoteCategoryScope = 'item';
    },
  },
});
