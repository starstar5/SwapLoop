<script setup lang="ts">
import { computed, ref } from 'vue';
import {
  ArrowRight,
  Connection,
  Check,
  CircleCheck,
  InfoFilled,
  Box,
  Plus,
  Goods,
  UserFilled,
  Refresh,
  Delete,
} from '@element-plus/icons-vue';
import PlanDiagram from '@/components/PlanDiagram.vue';
import { userById } from '@/domain/serverAdapter';

import { exchangeViewProps } from './props';

defineOptions({ inheritAttrs: false });
const props = defineProps(exchangeViewProps);

const emit = defineEmits(['reply', 'tell', 'refresh', 'load-more-history', 'hide-record', 'restore-record', 'restore-all']);
const hiddenPanelOpen = ref(false);
function personalRestoreAll(_kind?: string) {
  emit('restore-all', 'plans');
}
const awaiting = computed(
  () =>
    props.plans.filter(
      (plan: any) =>
        plan.status === 'pending' &&
        plan.entries.some((entry: any) => entry.owner === props.actorId && entry.reply === 'pending'),
    ).length,
);
const ordersCount = computed(() => props.plans.filter((plan) => plan.status === 'ordered').length);
function replyLabel(status: string, reply: string) {
  if (reply === 'accept') return '已同意';
  if (reply === 'reject') return '已拒绝';
  if (reply === 'closed') return status === 'expired' ? '方案已过期' : '方案已结束';
  return reply === 'pending' ? '等待你回复' : '参与方案';
}
function canHide(plan: any) {
  if (plan.status === 'pending') return false;
  if (plan.status === 'ordered') {
    return props.state.orders.some((order: any) => order.planId === plan.id && order.status === 'completed');
  }
  return true;
}
</script>

<template>
  <section class="content-page plans-page">
    <div class="page-heading">
      <div>
        <div class="section-kicker"><span class="kicker-dot" />YOUR EXCHANGE PLANS</div>
        <h1>每一次交换，都先征得同意。</h1>
        <p>看清自己交出什么、交给谁，再决定要不要交换。</p>
      </div>
      <el-button @click="$router.push('/market')"
        ><span class="el-icon"><Goods /></span>继续逛大厅</el-button
      ><el-button v-if="hiddenPlanIds.length" @click="hiddenPanelOpen = !hiddenPanelOpen">
        {{ hiddenPanelOpen ? '返回方案' : `已隐藏方案 ${hiddenPlanIds.length}` }} </el-button
      ><el-button @click="emit('refresh')"
        ><span class="el-icon"><Refresh /></span>刷新方案</el-button
      >
    </div>
    <aside class="plan-guide">
      <span class="guide-icon"
        ><span class="el-icon"><InfoFilled /></span
      ></span>
      <div class="guide-copy">
        <strong>系统自动查找合格交换方案</strong>
        <p>
          后台在有新发布或心愿修改时自动匹配，优先双人互换，再尝试三人循环；每位参与者的估值差须在 10%
          以内。只有方案参与人可以查看、确认和拒绝。
        </p>
      </div>
    </aside>
    <div v-if="hiddenPanelOpen" class="hidden-record-panel">
      <div class="hidden-record-panel-heading">
        <div><strong>已从本机方案列表移除</strong><small>这些方案仍保存在后端。</small></div>
        <el-button size="small" @click="personalRestoreAll('plans')">恢复全部</el-button>
      </div>
      <div v-for="id in hiddenPlanIds" :key="id" class="hidden-record-row">
        <span
          ><strong>交换方案 {{ id }}</strong
          ><small>仅当前浏览器隐藏</small></span
        >
        <el-button size="small" @click="emit('restore-record', 'plans', id)">恢复</el-button>
      </div>
    </div>
    <div v-else class="page-stat-row">
      <div class="page-stat-card">
        <span>已加载的方案</span><strong>{{ plans.length }}</strong
        ><span class="stat-icon stat-teal"
          ><span class="el-icon"><Connection /></span
        ></span>
      </div>
      <div class="page-stat-card">
        <span>等待你回复</span><strong>{{ awaiting }}</strong
        ><span class="stat-icon stat-gold"
          ><span class="el-icon"><UserFilled /></span
        ></span>
      </div>
      <div class="page-stat-card">
        <span>已建单的方案</span><strong>{{ ordersCount }}</strong
        ><span class="stat-icon stat-blue"
          ><span class="el-icon"><Box /></span
        ></span>
      </div>
    </div>
    <div v-if="!hiddenPanelOpen && !plans.length" class="empty-state page-empty">
      <span class="empty-state-icon"
        ><span class="el-icon"><Connection /></span
      ></span>
      <h3>心愿相遇时，方案会显示在这里</h3>
      <p>发布物品并设置心愿类别。只有全员同意，才会生成交换订单。</p>
      <el-button type="primary" @click="$router.push('/market')"
        ><span class="el-icon"><Plus /></span>去大厅发布物品</el-button
      >
    </div>
    <div v-else-if="!hiddenPanelOpen" class="plans-list">
      <article v-for="plan in plans" :key="plan.id" class="plan-card">
        <header class="plan-card-header">
          <div class="plan-heading-left">
            <span :class="['plan-kind', `plan-kind-${plan.entries.length}`]"
              ><span class="el-icon"><Connection /></span>{{ plan.entries.length }} 人{{
                plan.entries.length === 3 ? '循环' : '互换'
              }}</span
            >
            <div class="plan-heading-text">
              <strong>交换方案 {{ plan.id }}</strong
              ><span
                >{{ niceTime(plan.createdAt) }} ·
                {{
                  plan.status === 'pending'
                    ? '等待确认'
                    : plan.status === 'ordered'
                      ? '已生成订单'
                      : plan.status === 'expired'
                        ? '方案已过期'
                        : '原方案已拒绝'
                }}<template v-if="plan.status === 'pending'">
                  · {{ plan.acceptedCount }}/{{ plan.memberCount }} 人已同意</template
                ><template v-if="plan.expiresAt"> · 截止 {{ niceTime(plan.expiresAt) }}</template></span
              >
            </div>
          </div>
          <el-tag
            :type="plan.status === 'pending' ? 'warning' : plan.status === 'ordered' ? 'success' : 'info'"
            effect="plain"
            >{{
              plan.status === 'pending'
                ? '待确认'
                : plan.status === 'ordered'
                  ? '已建单'
                  : plan.status === 'expired'
                    ? '已过期'
                    : '已拒绝'
            }}</el-tag
          >
        </header>
        <PlanDiagram :plan="plan" :actor-id="actorId" :state="state" :money="money" :category="category" />
        <div v-if="canHide(plan)" class="record-management-actions">
          <el-button link @click="emit('hide-record', 'plans', plan.id)"
            ><el-icon><Delete /></el-icon>从我的列表移除</el-button
          >
        </div>
        <footer class="plan-card-footer">
          <div class="plan-participants">
            <span
              v-for="entry in plan.entries"
              :key="entry.owner"
              :class="['participant-name', entry.reply === 'accept' && 'participant-accepted']"
              >{{ entry.ownerName || userById[entry.owner]?.name || '同学'
              }}{{ entry.owner === actorId ? '（我）' : '' }} ·
              {{ replyLabel(plan.status, entry.reply) }}</span
            >
          </div>
          <div v-if="plan.status === 'pending' && plan.myDecision === 'WAITING'" class="plan-response-actions">
            <el-button
              :disabled="plan.entries.find((entry: any) => entry.owner === actorId)?.reply !== 'pending'"
              @click="emit('reply', plan.id, 'reject')"
              >不交换</el-button
            ><el-button
              type="primary"
              :disabled="plan.entries.find((entry: any) => entry.owner === actorId)?.reply !== 'pending'"
              @click="emit('reply', plan.id, 'accept')"
              ><span class="el-icon"><Check /></span>同意交换<span class="el-icon"><ArrowRight /></span
            ></el-button>
          </div>
          <el-button v-else-if="plan.status === 'ordered'" type="primary" @click="$router.push('/orders')"
            ><span class="el-icon"><CircleCheck /></span>查看交换订单<span class="el-icon"><ArrowRight /></span
          ></el-button>
        </footer>
      </article>
    </div>
    <div v-if="!hiddenPanelOpen && state.plans.length < historyTotal" class="history-more">
      <el-button :loading="historyLoading" @click="emit('load-more-history')">
        加载更多方案（已加载 {{ state.plans.length }} / {{ historyTotal }}）
      </el-button>
    </div>
  </section>
</template>
