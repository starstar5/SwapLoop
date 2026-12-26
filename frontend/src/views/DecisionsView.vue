<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ArrowRight, ArrowDown, Clock, Goods, Delete, Refresh, Switch, Search, Box,
  CircleCheck, Document, RefreshLeft, Timer, View } from '@element-plus/icons-vue';
import type { AgentStatsDto } from '@/api/types';
import PlanDiagram from '@/components/PlanDiagram.vue';
import * as agentApi from '@/api/agent';

import { exchangeViewProps } from './props';

defineOptions({ inheritAttrs: false });
const props = defineProps(exchangeViewProps);
const emit = defineEmits(['tell', 'load-more-logs', 'hide-record', 'open-hidden']);
const filter = ref('all');
const expanded = ref<Record<string, boolean>>({});
const stats = ref<AgentStatsDto | null>(null);
const statsLoading = ref(false);
const visible = computed(() =>
  filter.value === 'plans'
    ? props.logs.filter((log: any) => log.planId)
    : filter.value === 'unresolved'
      ? props.logs.filter((log: any) => log.rule === '暂时无解')
      : props.logs,
);
const eventTime = new Intl.DateTimeFormat('zh-CN', { hour: '2-digit', minute: '2-digit', hour12: false });
const grouped = computed(() => {
  const groups: any[] = [];
  for (const log of visible.value) {
    const date = new Date(log.at).toLocaleDateString('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' });
    let group = groups.at(-1);
    if (!group || group.date !== date) {
      group = { date, entries: [] };
      groups.push(group);
    }
    group.entries.push(log);
  }
  return groups;
});
function linked(log: any) {
  return props.state.plans.find((plan: any) => plan.id === log.planId);
}
const filters = [
  { id: 'all', label: '全部记录' },
  { id: 'plans', label: '方案与订单' },
  { id: 'unresolved', label: '未匹配' },
];
const eventLabels: Record<string, string> = {
  PUBLISHED: '物品发布', RELISTED: '重新上架', UPDATED: '物品更新',
  TIMEOUT: '方案超时', REPLIED: '回复方案', RECEIVED: '确认收货', RESCAN: '重新匹配',
};
const ruleIcons: Record<string, typeof Clock> = {
  双人优先: Switch, 三人循环: Refresh, 同人数择优: Document,
  暂时无解: Search, 等待全员确认: Timer, 超时释放: Clock,
  拒绝并重新匹配: RefreshLeft, 完成交换: CircleCheck,
};
function decisionIcon(log: { action?: string; rule: string }) {
  if (log.action === 'CREATE_ORDER') return Box;
  if (log.action === 'RECEIVE') return CircleCheck;
  return ruleIcons[log.rule] || Document;
}
function waitReason(code: string) {
  return (
    (
      {
        NO_CATEGORY: '心愿类别暂未匹配',
        PRICE_GAP: '估值价差超限',
        NO_CYCLE: '未组成可用交换环',
        UNKNOWN: '历史原因未分类',
      } as Record<string, string>
    )[code] || code
  );
}
async function loadStats() {
  statsLoading.value = true;
  try {
    stats.value = await agentApi.stats();
  } catch (error: any) {
    emit('tell', error?.response?.data?.message || '暂时无法加载匹配统计。', 'error');
  } finally {
    statsLoading.value = false;
  }
}
onMounted(() => {
  void loadStats();
});
</script>

<template>
  <section class="content-page decisions-page">
    <div class="page-heading">
      <div>
        <h1 class="page-title">{{ $route.meta.label }}</h1>
      </div>
      <el-button @click="$router.push('/market')"
        ><span class="el-icon"><Goods /></span>返回物品大厅</el-button
      ><el-button :icon="View" @click="emit('open-hidden')">
        已隐藏记录<span v-if="hiddenRecordCount">（{{ hiddenRecordCount }}）</span>
      </el-button>
    </div>
    <div class="record-layout">
      <section class="personal-records">
        <h2 class="decision-heading">决策记录</h2>
        <div class="decisions-toolbar" role="group" aria-label="筛选决策记录">
          <button v-for="entry in filters" :key="entry.id" type="button"
            :aria-pressed="filter === entry.id" @click="filter = entry.id">
            {{ entry.label }}
            <span v-if="entry.id === 'all'" class="filter-count">{{ logs.length }}</span>
          </button>
        </div>
        <div v-if="!grouped.length" class="empty-state page-empty">
          <span class="empty-state-icon"
            ><span class="el-icon"><Clock /></span
          ></span>
          <h3>{{ logs.length ? '这类个人记录还没有出现' : '你还没有交换记录' }}</h3>
          <p>发布闲置、确认方案或收货后，个人记录会显示在这里。</p>
          <el-button type="primary" @click="$router.push('/market')"
            >去物品大厅<span class="el-icon"><ArrowRight /></span
          ></el-button>
        </div>
        <div v-else class="log-timeline">
          <section v-for="day in grouped" :key="day.date" class="log-day">
            <div class="log-day-label">
              {{ day.date }}<span>{{ day.entries.length }} 条记录</span>
            </div>
            <div class="timeline-events">
              <article v-for="log in day.entries" :key="log.id" class="timeline-event">
                <div class="timeline-event-card">
                  <button
                    type="button"
                    class="event-summary"
                    :aria-expanded="!!expanded[log.id]"
                    @click="expanded[log.id] = !expanded[log.id]"
                  >
                    <el-icon class="event-icon" :class="{ expired: log.rule === '超时释放' }" aria-hidden="true">
                      <component :is="decisionIcon(log)" />
                    </el-icon>
                    <span class="event-summary-main">
                      <span class="event-kicker">{{ eventTime.format(new Date(log.at)) }} · {{ eventLabels[log.event] || log.event }}</span>
                      <strong>{{ log.result }}</strong>
                      <span class="event-meta">
                        {{ log.rule }}
                        <template v-if="linked(log)"> · 方案 {{ linked(log).id }} · {{ linked(log).entries.length }} 人</template>
                      </span>
                    </span>
                    <el-icon class="event-expand"><ArrowDown /></el-icon>
                  </button>
                  <div v-if="expanded[log.id]" class="event-details">
                    <strong>与你相关的判断和执行结果</strong>
                    <small v-if="log.event"> · 事件代码 {{ log.event }}</small>
                    <p v-for="(detail, index) in log.details" :key="index">
                      <span>{{ String(Number(index) + 1).padStart(2, '0') }}</span
                      >{{ detail }}
                    </p>
                    <PlanDiagram
                      v-if="linked(log)"
                      :plan="linked(log)"
                      :actor-id="actorId"
                      :state="state"
                      :money="money"
                      :category="category"
                    />
                    <div class="record-management-actions">
                      <el-button link :icon="Delete" @click="emit('hide-record', 'logs', log.id)">隐藏这条记录</el-button>
                    </div>
                  </div>
                </div>
              </article>
            </div>
          </section>
        </div>
        <div v-if="canLoadMoreRemoteLogs" class="market-load-more">
          <el-button :loading="remoteLogsLoading" @click="emit('load-more-logs')">加载更多决策记录</el-button>
        </div>
      </section>
      <aside class="agent-stats-panel">
        <div class="agent-stats-heading">
          <h2>全站匹配统计</h2>
          <el-button text :loading="statsLoading" :icon="Refresh" @click="loadStats">刷新统计</el-button>
        </div>
        <p v-if="!stats">{{ statsLoading ? '正在加载统计…' : '统计暂时不可用，请刷新重试。' }}</p>
        <template v-else>
          <table class="agent-trend">
            <caption>近七日活动 <span>按 UTC 日期统计</span></caption>
            <thead>
              <tr><th scope="col">日期</th><th scope="col">决策次数</th><th scope="col">生成方案</th><th scope="col">完成订单</th></tr>
            </thead>
            <tbody>
              <tr v-for="day in stats.daily" :key="day.date">
                <th scope="row"><time :datetime="day.date">{{ day.date.slice(5).replace('-', '/') }}</time></th>
                <td :class="{ nonzero: day.decisions }">{{ day.decisions }}</td>
                <td :class="{ nonzero: day.pairPlans + day.triplePlans }">{{ day.pairPlans + day.triplePlans }}</td>
                <td :class="{ nonzero: day.completedOrders }">{{ day.completedOrders }}</td>
              </tr>
            </tbody>
          </table>
          <h3>累计数据</h3>
          <div class="agent-stats-grid">
            <article>
              <span>决策次数</span><strong>{{ stats.decisionCount.toLocaleString() }}</strong
              ><small>含等待与生成方案</small>
            </article>
            <article>
              <span>平均搜索耗时</span
              ><strong>{{
                stats.averageSearchMs === null ? '暂无样本' : `${stats.averageSearchMs.toFixed(3)} ms`
              }}</strong
              ><small>{{ stats.timedSearchCount }} 次搜索计入平均值</small>
            </article>
            <article>
              <span>物品覆盖率</span
              ><strong>{{ stats.coveragePct === null ? '暂无样本' : `${stats.coveragePct.toFixed(1)}%` }}</strong
              ><small>{{ stats.matchedItems }} / {{ stats.totalItems }} 件物品进入过方案</small>
            </article>
            <article>
              <span>订单完成率</span
              ><strong>{{
                stats.orderCompletionPct === null ? '暂无样本' : `${stats.orderCompletionPct.toFixed(1)}%`
              }}</strong
              ><small>{{ stats.completedOrders }} / {{ stats.orderCount }} 笔订单完成</small>
            </article>
            <article>
              <span>拒绝后重新匹配率</span
              ><strong>{{ stats.rematchPct === null ? '暂无样本' : `${stats.rematchPct.toFixed(1)}%` }}</strong
              ><small>{{ stats.rematchedPlans }} / {{ stats.rejectedPlans }} 个被拒方案再次匹配</small>
            </article>
            <article>
              <span>方案构成</span><strong>双人 {{ stats.pairPlans }} · 三人 {{ stats.triplePlans }}</strong
              ><small>含之后拒绝或过期的方案</small>
            </article>
          </div>
          <section v-if="stats.waitReasons.length" class="agent-reasons">
            <h3>未匹配原因</h3>
            <p v-for="reason in stats.waitReasons" :key="reason.code">{{ waitReason(reason.code) }}<strong>{{ reason.count }} 次</strong></p>
          </section>
        </template>
      </aside>
    </div>
  </section>
</template>

<style scoped lang="scss">
.record-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(365px, 34%);
  gap: clamp(28px, 4vw, 64px);
  padding-bottom: 48px;
}
.personal-records, .agent-stats-panel {
  min-width: 0;
  border-top: 2px solid var(--ink);
  padding-top: 16px;
}
h2 { margin: 0; font-size: 20px; line-height: 32px; }
.decisions-toolbar {
  display: flex;
  gap: clamp(12px, 2vw, 30px);
  margin-top: 8px;
  border-bottom: 1px solid var(--line);
  button {
    background: transparent;
    border: 0;
    border-bottom: 3px solid transparent;
    padding: 12px 0;
    margin-bottom: -1px;
    color: var(--muted);
    font-size: 15px;
    &:hover, &[aria-pressed="true"] { color: var(--ink); }
    &[aria-pressed="true"] { font-weight: 650; border-color: var(--accent); }
  }
}
.filter-count { margin-left: 4px; font-size: 13px; color: var(--muted); }
.log-day { margin-top: 28px; }
.log-day-label {
  display: flex;
  align-items: baseline;
  gap: 12px;
  font-weight: 600;
  font-size: 15px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--line);
  span { font-size: 13px; font-weight: 400; color: var(--muted); }
}
.timeline-event { border-bottom: 1px solid var(--line); }
.event-summary {
  display: flex;
  align-items: center;
  gap: 16px;
  width: 100%;
  border: none;
  padding: 20px 8px;
  text-align: left;
  background: transparent;
  &:hover { background: #f1f1ed; }
  &[aria-expanded=true] .event-expand { transform: rotate(180deg); }
}
.event-icon.el-icon { font-size: 25px; color: var(--primary); }
.event-icon.expired { color: var(--accent); }
.event-expand.el-icon { font-size: 18px; color: var(--muted); }
.event-summary-main {
  display: grid;
  gap: 5px;
  flex: 1;
  color: var(--muted);
  font-size: 14px;
  line-height: 1.55;
  overflow-wrap: anywhere;
  strong { color: var(--ink); font-size: 17px; font-weight: 600; }
}
.event-details {
  padding: 18px 20px 0;
  background: white;
  overflow-wrap: anywhere;
  small { color: var(--muted); }
  p { display: flex; gap: 10px; font-size: 14px; line-height: 1.7; margin: 8px 0; }
  p span { color: var(--muted); }
  .plan-diagram { margin: 16px 0; }
}
.agent-stats-heading, .agent-reasons p {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.agent-stats-heading .el-button { padding-inline: 6px; color: var(--primary); }
.agent-stats-panel {
  font-size: 14px;
  font-variant-numeric: tabular-nums;
  h3, caption { font-size: 16px; font-weight: 600; margin: 24px 0 8px; text-align: left; }
  caption span { float: right; font-size: 13px; color: var(--muted); font-weight: 400; }
}
.agent-trend {
  width: 100%;
  border-collapse: collapse;
  text-align: right;
  font-family: Arial, var(--font-ui);
  th, td { padding: 7px 8px; border-bottom: 1px solid var(--line); font-weight: 400; }
  th:first-child { text-align: left; }
  thead { background: #ecece8; font-size: 14px; }
  tbody { font-size: 15px; }
  td { color: #6c7480; }
  .nonzero { color: var(--accent); font-weight: 700; }
}
.agent-stats-grid article {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 3px 8px;
  border-top: 1px solid var(--line);
  padding: 10px 0;
  strong { text-align: right; font-size: 15px; }
  small { grid-column: 1 / -1; font-size: 13px; color: var(--muted); }
}
.agent-reasons p { border-top: 1px solid var(--line); padding-top: 12px; margin: 0; }
@media (max-width: 930px) {
  .record-layout { grid-template-columns: minmax(0,1fr); }
}
@media (max-width: 560px) {
  .decisions-toolbar button { font-size: 14px; }
  .event-summary { gap: 10px; padding: 16px 0; }
  .event-summary-main strong { font-size: 16px; }
  .event-details { padding: 14px 8px 0; }
  .agent-trend th, .agent-trend td { padding-inline: 4px; }
}
</style>
