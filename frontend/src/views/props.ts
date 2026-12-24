import type { PropType } from 'vue';

const anyValue = Object as PropType<any>;

export const exchangeViewProps = {
  state: { type: anyValue, required: true, default: () => ({ items: [], plans: [] }) },
  actor: { type: anyValue, required: true, default: () => ({}) },
  actorId: { type: String, required: true, default: '' },
  items: { type: Array as PropType<any[]>, required: true, default: () => [] },
  plans: { type: Array as PropType<any[]>, default: () => [] },
  hiddenPlanIds: { type: Array as PropType<string[]>, default: () => [] },
  orders: { type: Array as PropType<any[]>, default: () => [] },
  hiddenOrderIds: { type: Array as PropType<string[]>, default: () => [] },
  logs: { type: Array as PropType<any[]>, default: () => [] },
  hiddenLogIds: { type: Array as PropType<string[]>, default: () => [] },
  categories: { type: Array as PropType<any[]>, required: true, default: () => [] },
  unreadCount: { type: Number, default: 0 },
  unreadPlans: { type: Number, default: 0 },
  canLoadMoreRemoteItems: { type: Boolean, default: false },
  canLoadMoreRemoteMineItems: { type: Boolean, default: false },
  remoteItemsLoading: { type: Boolean, default: false },
  remoteItemsTotal: { type: Number, default: 0 },
  remoteMineTotal: { type: Number, default: 0 },
  canLoadMoreRemoteLogs: { type: Boolean, default: false },
  remoteLogsLoading: { type: Boolean, default: false },
  money: {
    type: Function as PropType<(value: number) => string>,
    required: true,
    default: (value: number) => '¥' + (value / 100).toFixed(0),
  },
  itemAge: { type: Function as PropType<(stamp: number) => string>, required: true, default: () => '刚刚发布' },
  niceTime: {
    type: Function as PropType<(stamp: string | number) => string>,
    required: true,
    default: (stamp: string | number) => new Date(stamp).toLocaleString('zh-CN'),
  },
  category: {
    type: Function as PropType<(id: string) => any>,
    required: true,
    default: (id: string) => ({ id, label: '其他闲置', color: 'slate' }),
  },
  user: {
    type: Function as PropType<(id: string) => any>,
    required: true,
    default: (id: string) => ({ id, name: '同学', glyph: '?', color: 'slate' }),
  },
  search: { type: String, default: '' },
  selectedCategory: { type: String, default: 'all' },
  categoryScope: { type: String, default: 'item' },
  statusFilter: { type: String, default: 'available' },
  sortBy: { type: String, default: 'recent' },
  density: { type: String, default: 'comfortable' },
};
