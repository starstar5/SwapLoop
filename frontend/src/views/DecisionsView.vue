<script setup lang="ts">
import { computed, ref } from 'vue';
import { onMounted } from 'vue';
import {
  ArrowRight,
  Connection,
  CircleCheck,
  Clock,
  Box,
  Search,
  Goods,
  RefreshLeft,
  User,
  Warning,
  Delete,
} from '@element-plus/icons-vue';
import PlanDiagram from '@/components/PlanDiagram.vue';
import * as agentApi from '@/api/agent';

import { exchangeViewProps } from './props';

defineOptions({ inheritAttrs: false });
const props = defineProps(exchangeViewProps);
const emit = defineEmits(['tell', 'load-more-logs', 'hide-record', 'restore-record', 'restore-all']);
const filter = ref('all');
const expanded = ref<Record<string, boolean>>({});
const hiddenPanelOpen = ref(false);
const stats = ref<any>(null);
const statsLoading = ref(false);
const statsMax = computed(() =>
  Math.max(
    1,
    ...(stats.value?.daily || []).flatMap((day: any) => [
      day.decisions,
      day.pairPlans + day.triplePlans,
      day.completedOrders,
    ]),
  ),
);
const visible = computed(() =>
  filter.value === 'plans'
    ? props.logs.filter((log: any) => log.planId)
    : filter.value === 'unresolved'
      ? props.logs.filter((log: any) => log.rule === '暂时无解')
      : props.logs,
);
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
function icon(rule: string) {
  if (rule === '双人优先') return User;
  if (rule === '三人循环') return Connection;
  if (rule === '拒绝并重新匹配') return RefreshLeft;
  if (rule === '生成唯一订单') return Box;
  if (rule === '完成交换') return CircleCheck;
  if (rule === '暂时无解') return Search;
  return Warning;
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
        <div class="section-kicker"><span class="kicker-dot" />YOUR EXCHANGE HISTORY</div>
        <h1>每一次决定，都清清楚楚。</h1>
        <p>只看自己发布的物品、作出的选择，以及相应的交换进展。</p>
      </div>
      <el-button @click="$router.push('/market')"
        ><span class="el-icon"><Goods /></span>返回物品大厅</el-button
      ><el-button v-if="hiddenLogIds.length" @click="hiddenPanelOpen = !hiddenPanelOpen">
        {{ hiddenPanelOpen ? '返回记录' : `已隐藏记录 ${hiddenLogIds.length}` }}
      </el-button>
    </div>
    <section class="decision-rule-summary">
      <div class="rule-summary-mark">
        <span class="el-icon"><User /></span>
      </div>
      <div class="rule-summary-copy">
        <strong>本人可见的交换与匹配活动</strong><span>物品、方案与决策记录均由服务端按当前账号授权。</span>
      </div>
      <span class="rule-summary-tag">当前账号</span>
    </section>
    <section v-if="!hiddenPanelOpen" class="agent-stats-panel">
      <div class="agent-stats-heading">
        <div>
          <h2>匹配运行情况</h2>
          <p>全站累计指标与最近七个 UTC 自然日</p>
        </div>
        <el-button text :loading="statsLoading" @click="loadStats">刷新统计</el-button>
      </div>
      <div v-if="stats" class="agent-stats-grid">
        <article>
          <span>决策次数</span><strong>{{ stats.decisionCount.toLocaleString() }}</strong
          ><small>含等待与生成方案</small>
        </article>
        <article>
          <span>平均搜索耗时</span
          ><strong>{{
            stats.averageSearchMs === null ? '暂无样本' : `${stats.averageSearchMs.toFixed(3)} ms`
          }}</strong
          ><small>{{ stats.timedSearchCount }} 次计时搜索</small>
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
          <span>拒绝后再次获方案</span
          ><strong>{{ stats.rematchPct === null ? '暂无样本' : `${stats.rematchPct.toFixed(1)}%` }}</strong
          ><small>{{ stats.rematchedPlans }} / {{ stats.rejectedPlans }} 个被拒方案</small>
        </article>
        <article>
          <span>方案人数构成</span><strong>{{ stats.pairPlans }} 双人 · {{ stats.triplePlans }} 三人</strong
          ><small>含之后拒绝或过期的方案</small>
        </article>
      </div>
      <div v-if="stats" class="agent-trend">
        <div class="agent-trend-title">近七日活动</div>
        <div v-for="day in stats.daily" :key="day.date" class="agent-trend-row">
          <time>{{ day.date.slice(5) }}</time>
          <div class="agent-trend-bars">
            <span
              title="决策"
              :style="{ width: `${Math.max(day.decisions ? 4 : 0, (day.decisions / statsMax) * 100)}%` }"
            ></span
            ><span
              title="方案"
              :style="{
                width: `${Math.max(day.pairPlans + day.triplePlans ? 4 : 0, ((day.pairPlans + day.triplePlans) / statsMax) * 100)}%`,
              }"
            ></span
            ><span
              title="完成订单"
              :style="{
                width: `${Math.max(day.completedOrders ? 4 : 0, (day.completedOrders / statsMax) * 100)}%`,
              }"
            ></span>
          </div>
          <span class="agent-trend-count"
            >{{ day.decisions }} 次决策 · {{ day.pairPlans + day.triplePlans }} 个方案 ·
            {{ day.completedOrders }} 笔完成</span
          >
        </div>
        <div class="agent-trend-legend"><span>决策</span><span>方案</span><span>完成订单</span></div>
      </div>
      <div v-if="stats?.waitReasons?.length" class="agent-reasons">
        <span>无解原因</span
        ><el-tag v-for="reason in stats.waitReasons" :key="reason.code" effect="plain"
          >{{ waitReason(reason.code) }} · {{ reason.count }}</el-tag
        >
      </div>
    </section>
    <section v-if="hiddenPanelOpen" class="hidden-record-panel">
      <div class="hidden-record-panel-heading">
        <div><strong>已从本机记录列表移除</strong><small>这些记录仍保存在后端。</small></div>
        <el-button size="small" @click="emit('restore-all', 'logs')">恢复全部</el-button>
      </div>
      <div v-for="id in hiddenLogIds" :key="id" class="hidden-record-row">
        <span
          ><strong>决策记录 {{ id }}</strong
          ><small>仅当前浏览器隐藏</small></span
        >
        <el-button size="small" @click="emit('restore-record', 'logs', id)">恢复</el-button>
      </div>
    </section>
    <template v-else>
      <div class="decisions-toolbar">
        <button
          v-for="entry in [
            { id: 'all', label: '我的全部记录' },
            { id: 'plans', label: '我的方案与订单' },
            { id: 'unresolved', label: '我的未匹配记录' },
          ]"
          :key="entry.id"
          type="button"
          :class="['market-tab', filter === entry.id && 'market-tab-active']"
          @click="filter = entry.id"
        >
          {{ entry.label }}<span v-if="entry.id === 'all'" class="tab-quantity">{{ logs.length }}</span>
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
            {{ day.date }}<span>{{ day.entries.length }} 项个人活动</span>
          </div>
          <div class="timeline-events">
            <article v-for="log in day.entries" :key="log.id" class="timeline-event">
              <span
                class="timeline-dot"
                :class="{
                  'timeline-dot-quiet': log.rule === '暂时无解',
                  'timeline-dot-refused': log.rule === '拒绝并重新匹配',
                }"
              />
              <div class="timeline-event-card">
                <button
                  type="button"
                  class="event-summary"
                  :aria-expanded="!!expanded[log.id]"
                  @click="expanded[log.id] = !expanded[log.id]"
                >
                  <span class="event-icon"
                    ><span class="el-icon"><component :is="icon(log.rule)" /></span></span
                  ><span class="event-summary-main"
                    ><span class="event-kicker">{{ niceTime(log.at) }} · {{ log.event }}</span
                    ><strong>{{ log.result }}</strong
                    ><span class="event-meta"
                      ><el-tag size="small" effect="plain">{{ log.rule }}</el-tag
                      ><span v-if="linked(log)"
                        >我的方案 {{ linked(log).id }} · {{ linked(log).entries.length }} 人</span
                      ></span
                    ></span
                  ><span class="el-icon event-expand" :class="{ 'event-expand-open': expanded[log.id] }"
                    ><ArrowRight
                  /></span>
                </button>
                <div v-if="expanded[log.id]" class="event-details">
                  <strong>与你相关的判断和执行结果</strong>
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
                </div>
                <div class="record-management-actions">
                  <el-button link @click="emit('hide-record', 'logs', log.id)"
                    ><el-icon><Delete /></el-icon>从我的列表移除</el-button
                  >
                </div>
              </div>
            </article>
          </div>
        </section>
      </div>
      <div v-if="canLoadMoreRemoteLogs" class="market-load-more">
        <el-button :loading="remoteLogsLoading" @click="emit('load-more-logs')">加载更多决策记录</el-button>
      </div>
    </template>
  </section>
</template>
