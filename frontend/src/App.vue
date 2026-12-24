<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import {
  ArrowDown,
  ArrowRight,
  ArrowUp,
  Bell,
  Box,
  Check,
  Clock,
  Compass,
  Goods,
  List,
  Menu,
  QuestionFilled,
  Refresh,
  Switch,
} from '@element-plus/icons-vue';
import { userById, registerRemoteUser, normalizeWishes } from './domain/serverAdapter';
import { tokenKey } from './api/client';
import AccountEntry from './components/AccountEntry.vue';
import { useAuthStore } from './stores/auth';
import { useExchangeStore } from './stores/exchange';
import { usePersonalHiddenStore } from './stores/personalHidden';
import UsageGuide from './components/UsageGuide.vue';
import ItemDialog from './components/ItemDialog.vue';
import ConfirmDialog from './components/ConfirmDialog.vue';
import * as agentApi from './api/agent';
import * as socialApi from './api/social';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const exchange = useExchangeStore();
const personalHidden = usePersonalHiddenStore();
const active = computed(() => String(route.meta.label || '物品大厅'));
const sidebarOpen = ref(false);
const historyOpen = ref(false);
const guideOpen = ref(false);
const restoring = ref(!!localStorage.getItem(tokenKey));
const loading = ref(false);
const loadError = ref('');
const sessionNotice = ref('');
const ready = computed(() => auth.signedIn && !restoring.value && !loading.value && !loadError.value);
const saving = ref(false);
const search = ref('');
const selectedCategory = ref('all');
const categoryScope = ref<'item' | 'wish'>('item');
const statusFilter = ref('available');
const sortBy = ref('recent');
const density = ref('comfortable');
const itemEditor = ref<any>(null);
const confirmState = ref<any>(null);
const meetingEditor = ref<any>(null);
const profileOpen = ref(false);
const inboxOpen = ref(false);
const adviceOpen = ref(false);
const advice = ref<any>(null);
const adviceLoading = ref(false);
const profileDraft = ref({ nickname: '', bio: '' });
const inboxLoadingMore = ref(false);
const hiddenRecordsOpen = ref(false);
const pageCategories = computed(() => exchange.remoteCategories);
const visiblePlans = computed(() =>
  exchange.myPlans.filter((plan: any) => !personalHidden.isHidden('plans', plan.id)),
);
const visibleOrders = computed(() =>
  exchange.myOrders.filter((order: any) => !personalHidden.isHidden('orders', order.id)),
);
const visibleLogs = computed(() => exchange.myLogs.filter((log: any) => !personalHidden.isHidden('logs', log.id)));
const hiddenRecordRows = computed(() => [
  ...personalHidden.records.plans.map((id) => ({ kind: 'plans' as const, id, label: '交换方案' })),
  ...personalHidden.records.orders.map((id) => ({ kind: 'orders' as const, id, label: '交换订单' })),
  ...personalHidden.records.logs.map((id) => ({ kind: 'logs' as const, id, label: '决策记录' })),
]);
const filteredItems = computed(() => {
  const result = exchange.data.items.filter((item) => {
    if (statusFilter.value === 'mine') {
      if (item.owner !== exchange.actorId) return false;
    } else if (
      !exchange.hallIds.has(item.id) ||
      item.status !== 'available' ||
      (statusFilter.value === 'matching' && item.owner === exchange.actorId)
    ) {
      return false;
    }
    return true; // Both category scopes are applied by the server before pagination.
  });
  if (sortBy.value === 'value-high') result.sort((a: any, b: any) => b.value - a.value);
  else if (sortBy.value === 'value-low') result.sort((a: any, b: any) => a.value - b.value);
  else result.sort((a: any, b: any) => b.createdAt - a.createdAt);
  return result;
});
const historyKind = computed(() => route.path === '/orders' ? 'orders' : 'plans');
const pageVisible = ref(!document.hidden);
function updateVisibility() {
  pageVisible.value = !document.hidden;
  if (pageVisible.value && ['/plans', '/orders'].includes(route.path)) void refreshVisibleData();
}
watch(
  () => ready.value && pageVisible.value && (
    (route.path === '/plans' && exchange.myPlans.some((plan) => plan.status === 'pending')) ||
    (route.path === '/orders' && exchange.myOrders.some((order) => order.status === 'handover'))
  ),
  (poll, _, onCleanup) => {
    if (!poll) return;
    const timer = window.setInterval(() => refreshVisibleData(true), 5000);
    onCleanup(() => window.clearInterval(timer));
  },
);
function user(id: string) {
  const known = userById[id];
  if (known) return known;
  const nickname = exchange.data.items.find((item: any) => item.owner === id)?.ownerNickname || '同学';
  return { id, name: nickname, glyph: [...nickname][0] || '?', color: 'slate' };
}
function category(id: string) {
  return pageCategories.value.find((entry) => entry.id === id) || { label: '其他', color: 'slate' };
}
function money(value: number) {
  return '¥' + (value / 100).toLocaleString('zh-CN', { maximumFractionDigits: 2 });
}
function itemAge(stamp: number) {
  const hours = Math.max(0, Math.floor((Date.now() - stamp) / 3_600_000));
  return hours === 0 ? '刚刚发布' : hours < 24 ? `${hours} 小时前发布` : `${Math.floor(hours / 24)} 天前发布`;
}
function niceTime(stamp: string | number) {
  return new Date(stamp).toLocaleString('zh-CN', {
    month: 'numeric',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  });
}
function routeTo(path: string) {
  sidebarOpen.value = false;
  router.push(path);
}
function clearFilters() {
  search.value = '';
  selectedCategory.value = 'all';
  categoryScope.value = 'item';
  statusFilter.value = 'available';
}
function openPublish(wishes: string[] = []) {
  itemEditor.value = {
    mode: 'new',
    name: '',
    category: '',
    wishes: normalizeWishes(wishes, pageCategories.value),
    value: '',
    description: '',
    photo: '',
  };
}
function openGuide() {
  sidebarOpen.value = false;
  guideOpen.value = true;
}
function runSearchShortcut(event: KeyboardEvent) {
  if (
    (event.metaKey || event.ctrlKey) &&
    event.key.toLowerCase() === 'k' &&
    ready.value &&
    route.path === '/market' &&
    !document.querySelector('.el-overlay:not([style*="display: none"])')
  ) {
    event.preventDefault();
    document.querySelector<HTMLInputElement>('.search-box input')?.focus();
  }
}
function runEscape(event: KeyboardEvent) {
  if (event.key !== 'Escape') return;
  if (sidebarOpen.value) sidebarOpen.value = false;
  else if (guideOpen.value) guideOpen.value = false;
}
function closeEditor() {
  itemEditor.value = null;
}
async function openItem(item: any, mode: 'view' | 'edit' = 'view') {
  const current = await exchange.getItem(item.id);
  if (current && ready.value) itemEditor.value = { ...current, mode };
}
async function beginWish(item: any, listingId: string) {
  if (!listingId) return openPublish([item.category]);
  const listing = await exchange.getItem(listingId);
  if (!listing || listing.status !== 'available') return;
  itemEditor.value = { ...listing, mode: 'edit', wishes: normalizeWishes([...listing.wishes, item.category], pageCategories.value) };
}
async function saveItem(draft: any, id?: string) {
  if (saving.value) return;
  saving.value = true;
  try {
    if (await exchange.publish(draft, id)) closeEditor();
  } finally {
    saving.value = false;
  }
}
async function saveOrderPlace(
  orderId: string,
  form: { place: string; time: string; meeting: { version: number } },
) {
  if (!form.place?.trim() || !form.time || !(Date.parse(form.time) > Date.now()))
    return exchange.tell('请填写地点并选择未来的交接时间。', 'error');
  if (saving.value) return;
  saving.value = true;
  try {
    if (await exchange.setMeeting(orderId, form)) meetingEditor.value = null;
    else if (exchange.myOrders.find((order) => order.id === orderId)?.meeting?.version !== form.meeting.version)
      meetingEditor.value = null;
  } finally {
    saving.value = false;
  }
}
function openProfile() {
  profileDraft.value = {
    nickname: exchange.remoteProfile?.nickname || '',
    bio: exchange.remoteProfile?.bio || '',
  };
  profileOpen.value = true;
}
async function openInbox() {
  try {
    exchange.remoteInbox = await socialApi.inbox();
    inboxOpen.value = true;
  } catch (error: any) {
    exchange.tell(error?.response?.data?.message || '暂时无法加载通知。', 'error');
  }
}
async function loadMoreInbox() {
  const inbox = exchange.remoteInbox;
  if (inboxLoadingMore.value || inbox.page * inbox.size >= inbox.total) return;
  inboxLoadingMore.value = true;
  try {
    const next = await socialApi.inbox(inbox.page + 1, inbox.size);
    exchange.remoteInbox = {
      ...next,
      records: [...inbox.records, ...next.records],
      unreadCount: next.unreadCount,
    };
  } catch (error: any) {
    exchange.tell(error?.response?.data?.message || '更多通知暂时无法加载。', 'error');
  } finally {
    inboxLoadingMore.value = false;
  }
}
async function saveProfile() {
  if (await exchange.saveProfile(profileDraft.value.nickname, profileDraft.value.bio)) profileOpen.value = false;
}
function meetingInputTime(value?: string | null) {
  if (!value)
    return new Date(Date.now() + 86_400_000 - new Date().getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
  return new Date(new Date(value).getTime() - new Date(value).getTimezoneOffset() * 60_000)
    .toISOString()
    .slice(0, 16);
}
async function changeImage(imageId: string, offset?: number) {
  const editor = itemEditor.value;
  if (!editor || saving.value) return;
  const index = editor.imageIds.indexOf(imageId);
  if (index < 0) return;
  saving.value = true;
  try {
    const updated = await exchange.changeImage(editor, imageId, index, offset);
    if (updated && editor === itemEditor.value) Object.assign(editor, updated);
  } finally {
    saving.value = false;
  }
}
async function applyAdvice(suggestion: any) {
  const listing = await exchange.getItem(advice.value.itemId);
  if (!listing || listing.status !== 'available' || listing.owner !== exchange.actorId) {
    exchange.tell('物品状态有变化，请刷新后重新获取建议。', 'error');
    return;
  }
  const categoryId = pageCategories.value.find((entry: any) => entry.remoteId === suggestion.categoryId)?.id;
  if (!listing || !categoryId) return exchange.tell('类别或物品已变化，请重新获取建议。', 'error');
  const wishes =
    suggestion.type === 'ADD_CATEGORY' ? [...new Set([...listing.wishes, categoryId])] : listing.wishes;
  itemEditor.value = {
    ...listing,
    mode: 'edit',
    wishes,
    value: suggestion.type === 'ADJUST_VALUE' ? suggestion.suggestedValueCents : listing.value,
  };
  adviceOpen.value = false;
}
async function openAdvice(item: any) {
  adviceOpen.value = true;
  adviceLoading.value = true;
  advice.value = null;
  try {
    advice.value = await agentApi.recommendations(item.id);
  } catch (error: any) {
    exchange.tell(error?.response?.data?.message || '无法分析这件物品。', 'error');
    adviceOpen.value = false;
  } finally {
    adviceLoading.value = false;
  }
}
function requestReply(planId: string, decision: string) {
  if (decision === 'reject') confirmState.value = { kind: 'reject', planId };
  else void exchange.reply(planId, 'accept');
}
function requestWithdraw(item: any) {
  confirmState.value = { kind: 'withdraw', item };
}
function requestReceive(order: any) {
  confirmState.value = { kind: 'receive', order };
}
function confirmPending() {
  if (confirmState.value?.kind === 'withdraw') exchange.withdraw(confirmState.value.item.id);
  else if (confirmState.value?.kind === 'image-delete') void changeImage(confirmState.value.imageId);
  else if (confirmState.value?.kind === 'reject') void exchange.reply(confirmState.value.planId, 'reject');
  else if (confirmState.value?.kind === 'hide-record') {
    personalHidden.hide(confirmState.value.recordKind, confirmState.value.recordId);
    exchange.tell('已从当前浏览器的我的列表中移除。');
  } else if (confirmState.value?.order) exchange.confirmReceived(confirmState.value.order.id);
  confirmState.value = null;
}
function hideRecord(kind: 'plans' | 'orders' | 'logs', recordId: string) {
  confirmState.value = { kind: 'hide-record', recordKind: kind, recordId };
}
function restoreHiddenRecord(kind: 'plans' | 'orders' | 'logs', recordId: string) {
  personalHidden.restore(kind, recordId);
}
function restoreAllHiddenRecords(kind: 'plans' | 'orders' | 'logs') {
  personalHidden.restoreAll(kind);
}
async function loadWorkspace() {
  if (!auth.account || loading.value) return;
  loading.value = true;
  loadError.value = '';
  exchange.setActor(registerRemoteUser(auth.account));
  try {
    await exchange.loadRemote();
  } catch (error: any) {
    if (auth.signedIn)
      loadError.value = error.response?.data?.message || '交换数据暂时无法加载，请检查连接后重试。';
  } finally {
    loading.value = false;
  }
}

function logoutAccount(message = '') {
  auth.logout();
  exchange.reset();
  personalHidden.setAccount('');
  sessionNotice.value = message;
  loadError.value = '';
  guideOpen.value = sidebarOpen.value = historyOpen.value = false;
  inboxOpen.value = profileOpen.value = adviceOpen.value = false;
  itemEditor.value = meetingEditor.value = confirmState.value = advice.value = null;
  profileDraft.value = { nickname: '', bio: '' };
  clearFilters();
  sortBy.value = 'recent';
  density.value = 'comfortable';
  void router.replace('/market');
}

function expireSession() {
  logoutAccount('登录已失效，请重新登录。');
}

function syncSession(event: StorageEvent) {
  if (event.key === tokenKey || event.key === null) window.location.reload();
}

let refreshing = false;
async function refreshVisibleData(poll = false) {
  if (!ready.value || (poll && !pageVisible.value) || saving.value || itemEditor.value || meetingEditor.value) return;
  const history = route.path === '/plans' || route.path === '/orders';
  if (!history && refreshing) return;
  if (!history) refreshing = true;
  try {
    if (history) await exchange.refreshHistory(historyKind.value, poll ? 'poll' : 'refresh');
    else if (route.path === '/market') {
      await exchange.queryRemoteItems(exchange.remoteItemKeyword, exchange.remoteItemCategoryId, exchange.remoteCategoryScope);
    } else await exchange.loadRemote();
  } catch (error: any) {
    if (auth.signedIn) exchange.tell(error.response?.data?.message || '暂时无法刷新交换数据。', 'error');
  } finally {
    if (!history) refreshing = false;
  }
}

async function restoreRemoteSession() {
  restoring.value = true;
  loadError.value = '';
  try {
    await auth.restore();
  } catch {
    if (localStorage.getItem(tokenKey)) loadError.value = '暂时无法验证登录状态，请检查网络后重试。';
  } finally {
    restoring.value = false;
  }
}

watch(
  () => auth.account?.id,
  (id, _, onCleanup) => {
    if (!id) return;
    personalHidden.setAccount(id);
    sessionNotice.value = '';
    const timer = window.setTimeout(expireSession, Math.max(0, auth.serverExpiry - Date.now()));
    onCleanup(() => window.clearTimeout(timer));
    void loadWorkspace();
  },
);
watch(
  () => route.path,
  () => {
    sidebarOpen.value = false;
    if (ready.value) void refreshVisibleData();
  },
);
watch(guideOpen, (open) => {
  if (open) requestAnimationFrame(() => document.querySelector<HTMLElement>('.usage-close')?.focus());
  else requestAnimationFrame(() => document.querySelector<HTMLElement>('.topbar-help')?.focus());
});
watch(itemEditor, (item) => {
  if (item) requestAnimationFrame(() => document.querySelector<HTMLElement>('.item-dialog-close')?.focus());
});
watch([search, selectedCategory, categoryScope, () => route.path], (_value, _previous, onCleanup) => {
  if (!ready.value || route.path !== '/market') return;
  const timer = window.setTimeout(() => {
    if (!ready.value) return;
    const remoteCategory =
      selectedCategory.value !== 'all'
        ? pageCategories.value.find((entry: any) => entry.id === selectedCategory.value)?.remoteId || ''
        : '';
    if (exchange.remoteItemKeyword !== search.value.trim() || exchange.remoteItemCategoryId !== remoteCategory ||
        exchange.remoteCategoryScope !== categoryScope.value) {
      void exchange.queryRemoteItems(search.value, remoteCategory, categoryScope.value);
    }
  }, 280);
  onCleanup(() => window.clearTimeout(timer));
});
watch(inboxOpen, (open, _previous, onCleanup) => {
  if (!open || !auth.signedIn) return;
  const timer = window.setInterval(() => {
    if (!pageVisible.value || exchange.remoteInbox.page > 1 || inboxLoadingMore.value) return;
    void socialApi
      .inbox()
      .then((inbox) => {
        exchange.remoteInbox = inbox;
      })
      .catch((error: any) => exchange.tell(error?.response?.data?.message || '通知暂时无法刷新。', 'error'));
  }, 20_000);
  onCleanup(() => window.clearInterval(timer));
});
onMounted(() => {
  document.addEventListener('visibilitychange', updateVisibility);
  window.addEventListener('keydown', runSearchShortcut);
  window.addEventListener('keydown', runEscape);
  window.addEventListener('session-expired', expireSession);
  window.addEventListener('storage', syncSession);
  if (restoring.value) void restoreRemoteSession();
});
onUnmounted(() => {
  document.removeEventListener('visibilitychange', updateVisibility);
  window.removeEventListener('keydown', runSearchShortcut);
  window.removeEventListener('keydown', runEscape);
  window.removeEventListener('session-expired', expireSession);
  window.removeEventListener('storage', syncSession);
});
</script>

<template>
  <main v-if="restoring || loading" class="session-state" role="status">正在加载易物圈…</main>
  <main v-else-if="loadError" class="session-state" role="alert">
    <p>{{ loadError }}</p>
    <div>
      <el-button @click="logoutAccount()">返回登录</el-button>
      <el-button type="primary" @click="auth.account ? loadWorkspace() : restoreRemoteSession()">重试</el-button>
    </div>
  </main>
  <AccountEntry v-else-if="!auth.signedIn" :notice="sessionNotice" />
  <div v-else class="app-shell" :class="{ 'drawer-is-open': sidebarOpen }">
    <aside class="sidebar">
      <button type="button" class="brand" aria-label="返回物品大厅" @click="routeTo('/market')">
        <span class="brand-mark"
          ><span class="el-icon" style="font-size: 21px"><Refresh /></span></span
        ><span class="brand-type"><strong>易物圈</strong><span>CAMPUS EXCHANGE</span></span>
      </button>
      <button type="button" class="campus-pill" @click="openProfile">
        <span :class="['avatar', 'avatar-' + user(exchange.actorId).color]">{{
          user(exchange.actorId).glyph
        }}</span>
        <span class="actor-label">{{ user(exchange.actorId).name }}</span>
        <el-icon><ArrowRight /></el-icon>
      </button>
      <div class="nav-caption">校园交换</div>
      <nav class="main-nav" aria-label="主导航">
        <router-link to="/market" class="nav-link" active-class="nav-link-active"
          ><span class="nav-icon"
            ><span class="el-icon" style="font-size: 18px"><Goods /></span></span
          ><span>物品大厅</span></router-link
        >
        <router-link to="/plans" class="nav-link" active-class="nav-link-active"
          ><span class="nav-icon"
            ><span class="el-icon" style="font-size: 18px"><Switch /></span></span
          ><span>我的方案</span
          ><span v-if="exchange.unreadPlans" class="nav-count">{{ exchange.unreadPlans }}</span></router-link
        >
        <router-link to="/orders" class="nav-link" active-class="nav-link-active"
          ><span class="nav-icon"
            ><span class="el-icon" style="font-size: 18px"><Box /></span></span
          ><span>交换订单</span
          ><span v-if="exchange.myOrders.some((order: any) => order.status === 'handover')" class="nav-ping"
        /></router-link>
        <router-link to="/decisions" class="nav-link" active-class="nav-link-active"
          ><span class="nav-icon"
            ><span class="el-icon" style="font-size: 18px"><List /></span></span
          ><span>决策记录</span></router-link
        >
      </nav>
      <div class="nav-separator" />
      <button type="button" class="nav-link utility-link hidden-records-link" @click="hiddenRecordsOpen = true">
        <el-icon><Delete /></el-icon><span>已隐藏记录</span
        ><span v-if="personalHidden.hiddenCount" class="nav-count">{{ personalHidden.hiddenCount }}</span>
      </button>
      <button
        type="button"
        class="nav-link utility-link"
        :class="{ 'utility-active': historyOpen }"
        @click="historyOpen = !historyOpen"
      >
        <span class="nav-icon"
          ><span class="el-icon" style="font-size: 17px"><Clock /></span></span
        ><span>最近活动</span><span class="el-icon nav-trailing" style="font-size: 14px"><ArrowDown /></span>
      </button>
      <div v-if="historyOpen" class="sidebar-history">
        <button
          v-for="log in exchange.myLogs.slice(0, 4)"
          :key="log.id"
          type="button"
          class="sidebar-history-row"
          @click="routeTo('/decisions')"
        >
          <span class="history-pulse" /><span class="history-copy"
            >{{ log.result }}<span>{{ niceTime(log.at) }}</span></span
          >
        </button>
        <div v-if="!exchange.myLogs.length" class="sidebar-history-empty">
          你的发布、回复和交接活动会显示在这里。
        </div>
      </div>
      <div class="sidebar-bottom">
        <button type="button" class="sidebar-guide" aria-haspopup="dialog" @click="openGuide">
          <span class="el-icon"><QuestionFilled /></span><span>使用指引</span
          ><span class="el-icon nav-trailing"><ArrowUp /></span>
        </button>
      </div>
    </aside>
    <button
      v-if="sidebarOpen"
      class="drawer-scrim"
      type="button"
      aria-label="关闭导航"
      @click="sidebarOpen = false"
    />

    <main class="main-area">
      <header class="topbar">
        <button type="button" class="mobile-menu" aria-label="打开导航" @click="sidebarOpen = !sidebarOpen">
          <el-icon><Menu /></el-icon>
        </button>
        <div class="breadcrumb">
          <el-icon><Compass /></el-icon>易物圈 <span>›</span><span class="breadcrumb-current">{{ active }}</span>
        </div>
        <div class="topbar-right">
          <button
            type="button"
            class="icon-button notification-button"
            aria-label="打开通知收件箱"
            @click="openInbox"
          >
            <el-icon><Bell /></el-icon><span v-if="exchange.remoteInbox.unreadCount" class="notification-dot" />
          </button>
          <button type="button" class="icon-button topbar-help" aria-label="使用指引" @click="openGuide">
            <el-icon><QuestionFilled /></el-icon><span>使用指引</span>
          </button>
          <span class="topbar-divider" />
          <button
            type="button"
            class="actor-select-wrap profile-trigger"
            aria-label="编辑个人资料"
            @click="openProfile"
          >
            <span :class="['avatar', 'avatar-' + user(exchange.actorId).color, 'avatar-small']">{{
              user(exchange.actorId).glyph
            }}</span>
            <span class="actor-label">{{ user(exchange.actorId).name }}</span>
          </button>
          <el-button text @click="logoutAccount()">退出</el-button>
        </div>
      </header>
      <router-view v-slot="{ Component }"
        ><component
          :is="Component"
          :key="route.fullPath"
          :state="exchange.data"
          :actor="user(exchange.actorId)"
          :actor-id="exchange.actorId"
          :items="filteredItems"
          :plans="visiblePlans"
          :history-total="exchange.history[historyKind].total"
          :history-loading="exchange.history[historyKind].loading"
          @load-more-history="exchange.loadMoreHistory(historyKind)"
          :hidden-plan-ids="personalHidden.records.plans"
          :orders="visibleOrders"
          :hidden-order-ids="personalHidden.records.orders"
          :logs="visibleLogs"
          :hidden-log-ids="personalHidden.records.logs"
          :categories="pageCategories"
          :unread-count="exchange.remoteInbox.unreadCount"
          :unread-plans="exchange.unreadPlans"
          @inbox="openInbox"
          :money="money"
          :item-age="itemAge"
          :nice-time="niceTime"
          :category="category"
          :user="user"
          :search="search"
          :selected-category="selectedCategory"
          :category-scope="categoryScope"
          :status-filter="statusFilter"
          :sort-by="sortBy"
          :density="density"
          :remote-items-total="exchange.remoteItemsTotal"
          :remote-mine-total="exchange.remoteMineTotal"
          :can-load-more-remote-items="exchange.canLoadMoreRemoteItems"
          :can-load-more-remote-mine-items="exchange.remoteMinePage * 100 < exchange.remoteMineTotal"
          :remote-items-loading="exchange.remoteItemsLoading"
          :can-load-more-remote-logs="exchange.canLoadMoreRemoteLogs"
          :remote-logs-loading="exchange.remoteLogsLoading"
          @update:search="search = $event"
          @update:selected-category="selectedCategory = $event"
          @update:category-scope="categoryScope = $event"
          @update:status-filter="statusFilter = $event"
          @update:sort-by="sortBy = $event"
          @update:density="density = $event"
          @clear-filters="clearFilters"
          @publish="openPublish"
          @open-item="openItem"
          @edit-item="(item: any) => openItem(item, 'edit')"
          @withdraw-item="requestWithdraw"
          @relist-item="exchange.relist"
          @recommend="openAdvice"
          @reply="requestReply"
          @receive="requestReceive"
          @set-meeting="
            (order: any) =>
              (meetingEditor = {
                ...order,
                place: order.meeting?.place || '',
                time: meetingInputTime(order.meeting?.meetingAt || order.meeting?.time),
              })
          "
          @accept-meeting="exchange.acceptMeeting"
          @tell="exchange.tell"
          @refresh="refreshVisibleData"
          @load-more="
            statusFilter === 'mine' ? exchange.loadMoreRemoteMineItems() : exchange.loadMoreRemoteItems()
          "
          @load-more-logs="exchange.loadMoreRemoteLogs"
          @hide-record="hideRecord"
          @restore-record="restoreHiddenRecord"
          @restore-all="restoreAllHiddenRecords"
      /></router-view>
      <footer class="page-footer">
        <span>易物圈 <span>·</span> 把心意放进交换里</span><span>校园好物 · 同学互换 · 珍惜每份闲置</span>
      </footer>
    </main>

    <el-dialog
      v-model="guideOpen"
      class="usage-dialog"
      append-to-body
      :show-close="false"
      width="min(680px, calc(100vw - 28px))"
      destroy-on-close
    >
      <UsageGuide
        @close="guideOpen = false"
        @publish="
          () => {
            guideOpen = false;
            openPublish();
          }
        "
        @plans="
          () => {
            guideOpen = false;
            routeTo('/plans');
          }
        "
      />
    </el-dialog>
    <el-dialog
      :model-value="!!itemEditor"
      class="item-dialog-shell"
      append-to-body
      :show-close="false"
      :close-on-click-modal="false"
      :close-on-press-escape="!saving"
      destroy-on-close
      width="min(590px, calc(100vw - 28px))"
      @close="closeEditor"
    >
      <ItemDialog
        v-if="itemEditor"
        :key="itemEditor.mode + itemEditor.id"
        :item="itemEditor"
        :actor-id="exchange.actorId"
        :categories="pageCategories"
        :money="money"
        :item-age="itemAge"
        :category="category"
        :saving="saving"
        @close="closeEditor"
        @save="saveItem"
        @edit="(item: any) => (itemEditor = { ...item, mode: 'edit' })"
        @add-wish="beginWish"
        @move-image="changeImage"
        @delete-image="(imageId: string) => (confirmState = { kind: 'image-delete', imageId })"
      />
    </el-dialog>
    <el-dialog
      :model-value="!!meetingEditor"
      @close="meetingEditor = null"
      :title="meetingEditor?.meeting?.meetingAt ? '修改见面时间与地点' : '约好校内见面时间和地点'"
      append-to-body
      width="min(430px, calc(100vw - 32px))"
      ><el-form
        v-if="meetingEditor"
        :model="meetingEditor"
        label-position="top"
        @submit.prevent="saveOrderPlace(meetingEditor.id, meetingEditor)"
        ><el-form-item label="见面地点"
          ><el-input v-model="meetingEditor.place" maxlength="200" required placeholder="例如：图书馆东门" /><span
            class="form-hint"
            >建议选择校内方便找、人员较多的公共地点。</span
          ></el-form-item
        ><el-form-item label="见面时间"
          ><el-date-picker
            v-model="meetingEditor.time"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm"
            placeholder="选择交接时间"
          /><span class="form-hint">请选择未来时间。修改后，其他参与者需要重新确认。</span></el-form-item
        >
        <div class="dialog-footer">
          <el-button @click="meetingEditor = null">取消</el-button
          ><el-button type="primary" native-type="submit" :loading="saving">保存约定</el-button>
        </div></el-form
      ></el-dialog
    >
    <el-dialog v-model="profileOpen" title="我的校园资料" append-to-body width="min(440px, calc(100vw - 32px))"
      ><el-form :model="profileDraft" label-position="top" @submit.prevent="saveProfile"
        ><el-form-item label="校园昵称"
          ><el-input v-model="profileDraft.nickname" maxlength="32" show-word-limit required /></el-form-item
        ><el-form-item label="个人简介"
          ><el-input
            v-model="profileDraft.bio"
            type="textarea"
            :rows="4"
            maxlength="300"
            show-word-limit
            placeholder="简单介绍一下自己，最多 300 字"
        /></el-form-item>
        <div class="dialog-footer">
          <el-button @click="profileOpen = false">取消</el-button
          ><el-button type="primary" native-type="submit">保存资料</el-button>
        </div></el-form
      ></el-dialog
    >
    <el-dialog v-model="inboxOpen" title="我的消息" append-to-body width="min(540px, calc(100vw - 32px))"
      ><div class="inbox-header">{{ exchange.remoteInbox.unreadCount }} 条未读消息</div>
      <div v-if="!exchange.remoteInbox.records.length" class="inbox-empty">暂时没有新的交换消息</div>
      <button
        v-for="message in exchange.remoteInbox.records"
        :key="message.id"
        type="button"
        class="inbox-message"
        :class="{ 'inbox-message-unread': !message.readAt }"
        @click="exchange.markNotificationRead(message.id)"
      >
        <span class="inbox-message-dot" /><span
          ><strong>{{ message.message }}</strong
          ><small>{{ niceTime(message.createdAt) }}</small></span
        >
      </button>
      <div
        v-if="exchange.remoteInbox.page * exchange.remoteInbox.size < exchange.remoteInbox.total"
        class="market-load-more"
      >
        <el-button :loading="inboxLoadingMore" @click="loadMoreInbox">加载更多消息</el-button>
      </div></el-dialog
    >
    <el-dialog
      v-model="adviceOpen"
      title="这件物品的匹配建议"
      append-to-body
      width="min(560px, calc(100vw - 32px))"
      ><div v-if="adviceLoading" class="advice-empty">正在分析当前可见的交换条件…</div>
      <template v-else-if="advice"
        ><p class="advice-reason">{{ advice.reason }}</p>
        <div class="advice-counts">
          <span>同物主 {{ advice.filters.sameOwner }}</span
          ><span>心愿不符 {{ advice.filters.wrongCategory }}</span
          ><span>价差超限 {{ advice.filters.overBudget }}</span
          ><span>符合条件 {{ advice.filters.eligible }}</span>
        </div>
        <article
          v-for="(suggestion, index) in advice.suggestions"
          :key="suggestion.candidateItemId"
          class="advice-suggestion"
        >
          <span>{{ Number(index) + 1 }}</span>
          <div>
            <strong
              >{{ suggestion.type === 'ADD_CATEGORY' ? '考虑增加心愿类别' : '按实际价值评估是否调整估值' }} ·
              {{ suggestion.memberCount }} 人交换</strong
            >
            <p>{{ suggestion.message }}</p>
            <el-button size="small" @click="applyAdvice(suggestion)">{{
              suggestion.type === 'ADD_CATEGORY' ? '查看心愿修改' : '查看估值修改'
            }}</el-button>
          </div>
        </article>
        <div v-if="!advice.suggestions.length" class="advice-empty">
          目前没有可行的单项调整建议。系统会继续按当前条件匹配。
        </div>
        <p class="advice-note">建议仅供参考，不会自动修改物品资料或心愿。</p></template
      ></el-dialog
    >
    <el-dialog
      v-model="hiddenRecordsOpen"
      title="已从我的列表移除"
      append-to-body
      width="min(480px, calc(100vw - 32px))"
    >
      <p class="hidden-record-note">这些记录只在当前浏览器对当前账号隐藏，后端数据不受影响。</p>
      <div v-if="!hiddenRecordRows.length" class="inbox-empty">当前没有隐藏的记录。</div>
      <div v-for="record in hiddenRecordRows" :key="record.kind + ':' + record.id" class="hidden-record-row">
        <span
          ><strong>{{ record.label }} {{ record.id }}</strong
          ><small>当前账号的个人列表</small></span
        >
        <el-button size="small" @click="restoreHiddenRecord(record.kind, record.id)">恢复</el-button>
      </div>
      <template #footer>
        <el-button v-if="hiddenRecordRows.length" @click="personalHidden.restoreAll()">恢复全部</el-button>
        <el-button type="primary" @click="hiddenRecordsOpen = false">关闭</el-button>
      </template>
    </el-dialog>
    <ConfirmDialog
      v-if="confirmState"
      :state="confirmState"
      @cancel="confirmState = null"
      @confirm="confirmPending"
    />
    <div v-if="exchange.notice" class="toast" :class="'toast-' + exchange.notice.type" role="status">
      <span class="toast-mark"
        ><span class="el-icon"><Check /></span></span
      ><span>{{ exchange.notice.message }}</span
      ><button type="button" aria-label="关闭提醒" @click="exchange.notice = null">×</button>
    </div>
  </div>
</template>
