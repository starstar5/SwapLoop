<script setup lang="ts">
import ItemCover from '@/components/ItemCover.vue';
import { computed } from 'vue';
import {
  ArrowRight,
  Connection,
  ArrowUp,
  Filter,
  Grid,
  Picture,
  Plus,
  Search,
  Lock,
  Operation,
  Bell,
  Box,
  Switch,
} from '@element-plus/icons-vue';
import { exchangeViewProps } from './props';

defineOptions({ inheritAttrs: false });
const props = defineProps(exchangeViewProps);
const emit = defineEmits([
  'update:search',
  'update:selectedCategory',
  'update:categoryScope',
  'update:statusFilter',
  'update:sortBy',
  'update:density',
  'clearFilters',
  'publish',
  'openItem',
  'editItem',
  'withdrawItem',
  'relistItem',
  'recommend',
  'inbox',
  'loadMore',
]);
const searchShortcut = /Mac|iPhone|iPad/.test(navigator.platform) ? '⌘ K' : 'Ctrl K';
const groups = computed(() => props.categories.filter((c) => !c.parentId));
const activeGroup = computed(() => props.category(props.selectedCategory).parentId || props.selectedCategory);
const children = computed(() => props.categories.filter((c) => c.parentId === activeGroup.value));
const awaitingHandover = computed(() => props.orders.filter((order) => order.status === 'handover').length);
const activeFilters = computed(() =>
  [
    props.search.trim() ? `搜索：${props.search.trim()}` : '',
    props.selectedCategory !== 'all'
      ? `${props.categoryScope === 'wish' ? '心愿' : '物品'}：${props.categories.find((entry: any) => entry.id === props.selectedCategory)?.label || '分类'}`
      : '',
  ].filter(Boolean),
);
function update(key: string, value: any) {
  if (key === 'search') emit('update:search', value);
  if (key === 'selectedCategory') emit('update:selectedCategory', value);
  if (key === 'categoryScope') emit('update:categoryScope', value);
  if (key === 'statusFilter') emit('update:statusFilter', value);
  if (key === 'sortBy') emit('update:sortBy', value);
  if (key === 'density') emit('update:density', value);
}
function itemColor(item: any) {
  return props.category(item.category).color;
}
function loadMore() {
  if (props.remoteItemsLoading) return;
  emit('loadMore');
}
</script>

<template>
  <section class="market-section">
    <div class="market-intro">
      <div>
        <h1>物品大厅</h1>
        <p>发布闲置，选择心愿类别，系统会自动查找双人互换或三人循环方案。</p>
      </div>
      <el-button type="primary" size="large" @click="emit('publish')"
        ><el-icon><Plus /></el-icon>发布闲置</el-button
      >
    </div>
    <nav class="market-shortcuts" aria-label="我的交换进度">
      <router-link to="/plans"
        ><el-icon><Switch /></el-icon><span>待我回复</span><strong>{{ unreadPlans }}</strong
        ><el-icon><ArrowRight /></el-icon
      ></router-link>
      <router-link to="/orders"
        ><el-icon><Box /></el-icon><span>待交接订单</span><strong>{{ awaitingHandover }}</strong
        ><el-icon><ArrowRight /></el-icon
      ></router-link>
      <button type="button" @click="emit('inbox')">
        <el-icon><Bell /></el-icon><span>未读消息</span><strong>{{ unreadCount }}</strong
        ><el-icon><ArrowRight /></el-icon>
      </button>
    </nav>
    <div class="market-filterbar">
      <div class="market-filters">
        <button
          type="button"
          :class="['market-tab', statusFilter === 'available' && 'market-tab-active']"
          @click="update('statusFilter', 'available')"
        >
          全部好物<span class="tab-quantity">{{ remoteItemsTotal }}</span></button
        ><button
          type="button"
          :class="['market-tab', statusFilter === 'matching' && 'market-tab-active']"
          @click="update('statusFilter', 'matching')"
        >
          可以交换<span class="green-tab-dot" /></button
        ><button
          type="button"
          :class="['market-tab', statusFilter === 'mine' && 'market-tab-active']"
          @click="update('statusFilter', 'mine')"
        >
          我的闲置<span v-if="remoteMineTotal" class="tab-quantity">{{ remoteMineTotal }}</span>
        </button>
      </div>
      <div class="filter-actions">
        <label class="search-box"
          ><span class="el-icon"><Search /></span
          ><input
            :value="search"
            placeholder="搜索物品名称"
            maxlength="80"
            :aria-label="'搜索物品，按 Ctrl K 聚焦'"
            @input="update('search', ($event.target as HTMLInputElement).value)"
            @keydown.esc="update('search', '')"
          /><kbd>{{ searchShortcut }}</kbd></label
        ><el-select
          :model-value="sortBy"
          class="sort-select"
          aria-label="物品排序"
          @update:model-value="update('sortBy', $event)"
          ><el-option label="最近发布" value="recent" /><el-option
            label="估值由低到高"
            value="value-low" /><el-option label="估值由高到低" value="value-high"
        /></el-select>
        <div class="view-toggle">
          <button
            type="button"
            :class="{ 'view-active': density === 'comfortable' }"
            aria-label="宽松网格"
            @click="update('density', 'comfortable')"
          >
            <span class="el-icon"><Grid /></span></button
          ><button
            type="button"
            :class="{ 'view-active': density === 'compact' }"
            aria-label="紧凑网格"
            @click="update('density', 'compact')"
          >
            <span class="el-icon"><Operation /></span>
          </button>
        </div>
      </div>
    </div>
    <div class="category-row">
      <button
        type="button"
        :class="['category-chip', selectedCategory === 'all' && 'category-selected']"
        :aria-pressed="selectedCategory === 'all'"
        @click="update('selectedCategory', 'all')"
      >
        {{ categoryScope === 'item' ? '全部物品类别' : '全部心愿类别' }}</button
      ><button
        v-for="cat in groups"
        :key="cat.id"
        type="button"
        :class="['category-chip', activeGroup === cat.id && 'category-selected']"
        :aria-pressed="activeGroup === cat.id"
        @click="update('selectedCategory', selectedCategory === cat.id ? 'all' : cat.id)"
      >
        {{ cat.label }}</button
      ><button
        type="button"
        :class="['category-more', categoryScope === 'wish' && 'category-more-active']"
        :aria-pressed="categoryScope === 'wish'"
        @click="update('categoryScope', categoryScope === 'wish' ? 'item' : 'wish')"
      >
        <span class="el-icon"><Filter /></span>{{ categoryScope === 'wish' ? '按物品类别' : '按心愿筛选' }}
      </button>
    </div>
    <div v-if="children.length" class="category-row category-children" role="group" aria-label="子类筛选">
      <button v-for="option in [{ id: activeGroup, label: '全部' + category(activeGroup).label }, ...children]"
        :key="option.id" type="button" class="category-chip"
        :class="{ 'category-selected': selectedCategory === option.id }"
        :aria-pressed="selectedCategory === option.id" @click="update('selectedCategory', option.id)">
        {{ option.label }}
      </button>
    </div>
    <div class="results-toolbar" aria-live="polite">
      <span
        ><template v-if="remoteItemsLoading">正在查找物品…</template
        ><template v-else
          >当前显示 <strong>{{ items.length }}</strong> 件好物</template
        ></span
      >
      <div v-if="activeFilters.length" class="active-filter-list">
        <span v-for="filter in activeFilters" :key="filter" class="active-filter-chip">{{ filter }}</span
        ><button type="button" class="clear-active-filters" @click="$emit('clearFilters')">清除条件</button>
      </div>
    </div>
    <div :class="['item-grid', density === 'compact' && 'item-grid-compact']">
      <article
        v-for="item in items"
        :key="item.id"
        :class="['item-card', item.owner === actor.id && 'item-card-own']"
      >
        <button
          type="button"
          class="item-image-link"
          :aria-label="'查看 ' + item.name + ' 详情'"
          @click="$emit('openItem', item)"
        >
          <div :class="['item-image', 'item-image-' + itemColor(item)]">
            <ItemCover v-if="item.imageUrls[0]" :address="item.imageUrls[0]" :alt="item.name" /><span
              v-else
              class="photo-placeholder item-card-placeholder"
              ><span class="el-icon"><Picture /></span><span>暂无照片</span></span
            ><span class="image-category-badge">{{ category(item.category).label }}</span
            ><span v-if="item.status !== 'available'" class="image-state-overlay"
              ><el-tag size="small" effect="plain">{{
                item.status === 'locked'
                  ? '等待确认'
                  : item.status === 'handover'
                    ? '待交接'
                    : item.status === 'exchanged'
                      ? '已交换'
                      : '已下架'
              }}</el-tag></span
            >
          </div>
        </button>
        <div class="item-card-body">
          <div class="item-card-topline">
            <span class="item-condition"
              ><span />{{
                item.status === 'available'
                  ? '在架'
                  : item.status === 'withdrawn'
                    ? '已下架'
                    : item.status === 'locked'
                      ? '已锁定'
                      : '已交换'
              }}</span
            ><span class="item-time">{{ itemAge(item.createdAt) }}</span>
          </div>
          <h3>{{ item.name }}</h3>
          <p class="item-description">{{ item.description || '发布者暂未补充说明。' }}</p>
          <div class="wish-line">
            <span class="wish-label"
              ><span class="el-icon"><Connection /></span>想换</span
            ><el-tag
              v-for="wish in item.wishes"
              :key="wish"
              size="small"
              effect="plain"
              :class="'wish-' + category(wish).color"
              >{{ category(wish).label }}</el-tag
            >
          </div>
          <div class="item-value-row">
            <div>
              <span class="item-value-caption">物品估值</span
              ><strong class="item-price">{{ money(item.value) }}</strong>
            </div>
            <span class="price-rule"
              ><span class="el-icon"><Lock /></span>价差 ≤10%</span
            >
          </div>
          <div class="item-card-footer">
            <div class="seller-info">
              <span :class="['avatar', 'avatar-' + (user(item.owner).color || 'slate'), 'avatar-small']">{{
                user(item.owner).glyph
              }}</span
              >{{ user(item.owner).name }}{{ item.owner === actor.id ? ' · 我' : '' }}
            </div>
            <span class="seller-verified" v-if="item.imageIds.length > 1">{{ item.imageIds.length }} 张照片</span>
          </div>
          <div v-if="item.owner === actor.id && item.status === 'available'" class="owner-actions">
            <el-button link type="primary" @click="$emit('editItem', item)">编辑物品与心愿</el-button
            ><el-button link type="success" @click="$emit('recommend', item)">匹配建议</el-button
            ><el-button link type="danger" @click="$emit('withdrawItem', item)">下架物品</el-button>
          </div>
          <div v-else-if="item.owner === actor.id && item.status === 'withdrawn'" class="owner-actions">
            <el-button link type="primary" @click="$emit('editItem', item)">编辑物品与心愿</el-button
            ><el-button link type="primary" @click="$emit('relistItem', item.id)">重新上架</el-button>
          </div>
          <button v-else type="button" class="item-card-action" @click="$emit('openItem', item)">
            {{ item.owner === actor.id ? '查看物品' : '查看详情' }}<span class="el-icon"><ArrowUp /></span>
          </button>
        </div>
      </article>
    </div>
    <div v-if="!items.length && !remoteItemsLoading" class="empty-state">
      <span class="empty-state-icon"
        ><span class="el-icon"><Search /></span
      ></span>
      <h3>还没有找到合适的物品</h3>
      <p>试试其他类别或关键词，或先发布一件闲置。</p>
      <el-button @click="$emit('clearFilters')">清除筛选</el-button
      ><el-button type="primary" @click="$emit('publish')"
        ><span class="el-icon"><Plus /></span>发布闲置</el-button
      >
    </div>
    <div v-if="canLoadMoreRemoteItems && statusFilter !== 'mine'" class="market-load-more">
      <el-button :loading="remoteItemsLoading" @click="loadMore">加载更多物品</el-button>
    </div>
    <div v-if="statusFilter === 'mine' && canLoadMoreRemoteMineItems" class="market-load-more">
      <el-button :loading="remoteItemsLoading" @click="$emit('loadMore')">加载更多个人物品</el-button>
    </div>
  </section>
</template>

<style scoped lang="scss">
.market-intro {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.market-intro h1 {
  margin: 0 0 6px;
  color: #253d31;
  font-size: 28px;
}
.market-intro p {
  margin: 0;
  color: #68746b;
  line-height: 1.65;
  font-size: 14px;
}
.market-intro .el-button {
  padding-inline: 20px;
  border-radius: 9px;
  background: #3c714f;
  border-color: #3c714f;
}
.market-intro .el-icon {
  margin-right: 6px;
}
.market-shortcuts {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  background: linear-gradient(115deg, #e5efe2, #f1f2e6);
  padding: 18px 0;
  border-radius: 14px;
  margin: 24px 0 26px;
  > * {
    display: flex;
    align-items: center;
    gap: 12px;
    border: 0;
    background: none;
    padding: 6px clamp(14px, 2vw, 32px);
    color: #395d43;
    text-decoration: none;
    font-size: 14px;
    &:hover {
      color: #1e452b;
      text-decoration: underline;
      text-underline-offset: 4px;
    }
    & + * {
      border-left: 1px solid #d1decc;
    }
  }
  strong {
    margin-left: auto;
    font-size: 26px;
    font-variant-numeric: tabular-nums;
  }
  .el-icon:first-child {
    font-size: 21px;
  }
  .el-icon:last-child {
    color: #718b70;
  }
}
@media (max-width: 960px) {
  .market-shortcuts > * {
    gap: 6px;
    padding: 6px 10px;
  }
  .market-shortcuts .el-icon:last-child {
    display: none;
  }
}
@media (max-width: 600px) {
  .market-intro h1 {
    font-size: 24px;
  }
  .market-intro p {
    display: none;
  }
  .market-shortcuts {
    padding: 12px 0;
    margin: 18px 0;
  }
  .market-shortcuts > * {
    flex-direction: column;
    gap: 4px;
    font-size: 12px;
    padding: 0 4px;
  }
  .market-shortcuts .el-icon:first-child {
    display: none;
  }
  .market-shortcuts strong {
    margin: 0;
    font-size: 21px;
    order: -1;
  }
}
</style>
