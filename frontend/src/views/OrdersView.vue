<script setup lang="ts">
import { computed, ref } from 'vue';
import {
  ArrowDown,
  ArrowRight,
  Connection,
  CircleCheck,
  Clock,
  Compass,
  Box,
  Lock,
  Goods,
  Delete,
} from '@element-plus/icons-vue';
import { userById } from '@/domain/serverAdapter';

import { exchangeViewProps } from './props';

defineOptions({ inheritAttrs: false });
const props = defineProps(exchangeViewProps);

const emit = defineEmits([
  'receive',
  'setMeeting',
  'acceptMeeting',
  'refresh',
  'hide-record',
  'restore-record',
  'restore-all',
]);
const hiddenPanelOpen = ref(false);
function restoreAllHiddenOrders() {
  emit('restore-all', 'orders');
}
const handoverCount = computed(() => props.orders.filter((order: any) => order.status === 'handover').length);
const completeCount = computed(() => props.orders.filter((order: any) => order.status === 'completed').length);
function participant(id: string) {
  return userById[id] || { name: '同学', glyph: '?', color: 'slate' };
}
function itemFrom(order: any, id: string) {
  return props.state.items.find((entry: any) => entry.id === id);
}
function formattedTime(value: string) {
  return new Date(value).toLocaleString('zh-CN', {
    month: 'numeric',
    day: 'numeric',
    weekday: 'short',
    hour: '2-digit',
    minute: '2-digit',
  });
}
</script>

<template>
  <section class="content-page orders-page">
    <div class="page-heading">
      <div>
        <div class="section-kicker"><span class="kicker-dot" />YOUR EXCHANGE ORDERS</div>
        <h1>说好了，就当面换好。</h1>
        <p>约好校内见面时间，核对物品后再确认收货。</p>
      </div>
      <el-button @click="$router.push('/plans')"
        ><span class="el-icon"><Connection /></span>返回方案</el-button
      ><el-button v-if="hiddenOrderIds.length" @click="hiddenPanelOpen = !hiddenPanelOpen">
        {{ hiddenPanelOpen ? '返回订单' : `已隐藏订单 ${hiddenOrderIds.length}` }} </el-button
      ><el-button @click="emit('refresh')">刷新订单</el-button>
    </div>
    <div v-if="hiddenPanelOpen" class="hidden-record-panel">
      <div class="hidden-record-panel-heading">
        <div><strong>已从本机订单列表移除</strong><small>这些订单仍保存在后端。</small></div>
        <el-button size="small" @click="restoreAllHiddenOrders">恢复全部</el-button>
      </div>
      <div v-for="id in hiddenOrderIds" :key="id" class="hidden-record-row">
        <span
          ><strong>交换订单 {{ id }}</strong
          ><small>仅当前浏览器隐藏</small></span
        >
        <el-button size="small" @click="emit('restore-record', 'orders', id)">恢复</el-button>
      </div>
    </div>
    <div class="page-stat-row">
      <div class="page-stat-card">
        <span>我的交换订单</span><strong>{{ orders.length }}</strong
        ><span class="stat-icon stat-teal"
          ><span class="el-icon"><Box /></span
        ></span>
      </div>
      <div class="page-stat-card">
        <span>等待当面交接</span><strong>{{ handoverCount }}</strong
        ><span class="stat-icon stat-gold"
          ><span class="el-icon"><Clock /></span
        ></span>
      </div>
      <div class="page-stat-card">
        <span>已完成交换</span><strong>{{ completeCount }}</strong
        ><span class="stat-icon stat-blue"
          ><span class="el-icon"><CircleCheck /></span
        ></span>
      </div>
    </div>
    <div v-if="!hiddenPanelOpen && !orders.length" class="empty-state page-empty">
      <span class="empty-state-icon"
        ><span class="el-icon"><Box /></span
      ></span>
      <h3>全员同意方案后，订单会显示在这里</h3>
      <p>请先到方案中分别核对交接关系并确认。</p>
      <el-button type="primary" @click="$router.push('/plans')"
        >查看我的方案<span class="el-icon"><ArrowRight /></span
      ></el-button>
    </div>
    <div v-else-if="!hiddenPanelOpen" class="orders-list">
      <article v-for="order in orders" :key="order.id" class="order-card">
        <header class="order-header">
          <div class="plan-heading-left">
            <span
              :class="[
                'plan-kind',
                `plan-kind-${state.plans.find((plan: any) => plan.id === order.planId)?.entries.length}`,
              ]"
              ><span class="el-icon"><Box /></span>交换订单</span
            >
            <div class="plan-heading-text">
              <strong>交换订单 {{ order.id }}</strong
              ><span>来自方案 {{ order.planId }} · {{ niceTime(order.createdAt) }}</span>
            </div>
          </div>
          <el-tag :type="order.status === 'handover' ? 'warning' : 'success'" effect="plain">{{
            order.status === 'handover' ? '待交接' : '已完成'
          }}</el-tag>
        </header>
        <div class="order-partner-strip">
          <div class="order-partners">
            <span
              v-for="entry in state.plans.find((plan: any) => plan.id === order.planId)?.entries"
              :key="entry.owner"
              class="order-partner"
              ><span :class="['avatar', 'avatar-' + participant(entry.owner).color, 'avatar-small']">{{
                participant(entry.owner).glyph
              }}</span
              >{{ entry.ownerName || participant(entry.owner).name
              }}{{ entry.owner === actorId ? '（我）' : '' }}</span
            >
          </div>
          <div class="handover-counter">
            <span
              >{{ order.receivedCount ?? order.received.length }}/{{
                order.memberCount ?? state.plans.find((plan: any) => plan.id === order.planId)?.entries.length
              }}
              人已确认收货</span
            ><el-progress
              :percentage="
                Math.round(
                  ((order.receivedCount ?? order.received.length) /
                    (order.memberCount ??
                      state.plans.find((plan: any) => plan.id === order.planId).entries.length)) *
                    100,
                )
              "
              :show-text="false"
              :stroke-width="5"
            />
          </div>
        </div>
        <div class="order-divider" />
        <div class="order-delivery-cards">
          <div
            v-for="entry in state.plans.find((plan: any) => plan.id === order.planId)?.entries"
            :key="entry.itemId"
            class="delivery-card"
            :class="{ 'delivery-own': entry.owner === actorId }"
          >
            <el-image
              v-if="itemFrom(order, entry.itemId)?.photo"
              :src="itemFrom(order, entry.itemId)?.photo"
              :alt="entry.itemName"
              fit="cover"
              class="delivery-image"
            /><span v-else class="delivery-image photo-placeholder">暂无照片</span>
            <div class="delivery-card-body">
              <div class="delivery-item-name">
                {{ entry.itemName }} <el-tag v-if="entry.owner === actorId" size="small">我的物品</el-tag>
              </div>
              <div class="delivery-line">
                {{ entry.ownerName || participant(entry.owner).name }} <span class="el-icon"><ArrowRight /></span>
                {{ entry.giveToName || participant(entry.giveTo).name }} <span>物品交付方向</span>
              </div>
              <div class="delivery-line delivery-receive">
                <span class="el-icon"><ArrowDown /></span
                ><template v-if="entry.owner === actorId"
                  >你将从 {{ entry.receiveFromName || participant(entry.receiveFrom).name }} 领取</template
                ><template v-else
                  >{{ entry.receiveFromName || participant(entry.receiveFrom).name }} 将物品交给
                  {{ entry.ownerName || participant(entry.owner).name }}</template
                >
              </div>
            </div>
            <el-tag v-if="entry.owner !== actorId" effect="plain">由参与者分别确认</el-tag
            ><el-tag v-else :type="order.received.includes(entry.owner) ? 'success' : 'warning'" effect="plain">{{
              order.received.includes(entry.owner) ? '已确认收货' : '待本人确认'
            }}</el-tag>
          </div>
        </div>
        <div class="order-meeting">
          <span class="meeting-icon"
            ><span class="el-icon"><Compass /></span
          ></span>
          <div class="meeting-copy">
            <strong>校内当面交换，记得仔细验货</strong
            ><span>{{
              order.meeting?.meetingAt
                ? `${order.meeting.place} · ${formattedTime(order.meeting.meetingAt)}`
                : order.meeting
                  ? '还没有交接安排。'
                  : '安排加载失败，请刷新重试。'
            }}</span
            ><small v-if="order.meeting?.meetingAt"
              >{{ order.meeting.acceptedCount }} / {{ order.meeting.memberCount }} 人已确认安排</small
            >
          </div>
          <el-button
            v-if="order.status === 'handover' && order.meeting"
            link
            type="primary"
            @click="emit('setMeeting', order)"
            >{{ order.meeting?.meetingAt ? '修改安排' : '提议安排'
            }}<span class="el-icon"><ArrowRight /></span></el-button
          ><el-button
            v-if="order.status === 'handover' && order.meeting?.meetingAt && !order.meeting.myAccepted"
            type="primary"
            plain
            @click="emit('acceptMeeting', order.id)"
            >确认这个安排</el-button
          ><el-tag v-else-if="order.meeting?.myAccepted" type="success" effect="plain">你已确认安排</el-tag>
        </div>
        <footer class="order-footer">
          <div class="handover-hint">
            <span class="el-icon"><Lock /></span>在校内公共地点当面验货，收到物品后再确认。
          </div>
          <el-button
            v-if="order.status === 'handover' && !order.received.includes(actorId)"
            type="primary"
            @click="emit('receive', order)"
            ><span class="el-icon"><Box /></span>我已收货，确认交换<span class="el-icon"
              ><ArrowRight /></span></el-button
          ><el-tag v-else-if="order.received.includes(actorId) && order.status === 'handover'" type="success"
            >你已确认收货，等待其他同学</el-tag
          ><el-tag v-else type="success"
            ><span class="el-icon"><CircleCheck /></span>全员已收货，交换完成</el-tag
          >
        </footer>
        <div v-if="order.status === 'completed'" class="record-management-actions">
          <el-button link @click="emit('hide-record', 'orders', order.id)"
            ><el-icon><Delete /></el-icon>从我的列表移除</el-button
          >
        </div>
      </article>
    </div>
  </section>
</template>
