import { defineStore } from 'pinia';

type RecordKind = 'plans' | 'orders' | 'logs';
type HiddenRecords = Record<RecordKind, string[]>;

const emptyHiddenRecords = (): HiddenRecords => ({ plans: [], orders: [], logs: [] });

function storageKey(accountId: string) {
  return `yiwuquan.hidden-records.v1.${accountId}`;
}

export const usePersonalHiddenStore = defineStore('personal-hidden-records', {
  state: () => ({
    accountId: '',
    records: emptyHiddenRecords(),
  }),
  getters: {
    hiddenCount: (state) => state.records.plans.length + state.records.orders.length + state.records.logs.length,
  },
  actions: {
    setAccount(accountId: string) {
      if (accountId === this.accountId) return;

      this.accountId = accountId;
      this.records = emptyHiddenRecords();
      if (!accountId) return;

      try {
        const saved = JSON.parse(localStorage.getItem(storageKey(accountId)) || '{}');
        this.records = {
          plans: Array.isArray(saved.plans)
            ? saved.plans.filter((id: unknown): id is string => typeof id === 'string')
            : [],
          orders: Array.isArray(saved.orders)
            ? saved.orders.filter((id: unknown): id is string => typeof id === 'string')
            : [],
          logs: Array.isArray(saved.logs)
            ? saved.logs.filter((id: unknown): id is string => typeof id === 'string')
            : [],
        };
      } catch {
        this.records = emptyHiddenRecords();
      }
    },
    isHidden(kind: RecordKind, id: string) {
      return this.records[kind].includes(id);
    },
    hide(kind: RecordKind, id: string) {
      if (!this.accountId || this.records[kind].includes(id)) return;
      this.records[kind].push(id);
      this.save();
    },
    restore(kind: RecordKind, id: string) {
      this.records[kind] = this.records[kind].filter((entry) => entry !== id);
      this.save();
    },
    restoreAll(kind?: RecordKind) {
      if (kind) this.records[kind] = [];
      else this.records = emptyHiddenRecords();
      this.save();
    },
    save() {
      if (!this.accountId) return;
      localStorage.setItem(storageKey(this.accountId), JSON.stringify(this.records));
    },
  },
});
