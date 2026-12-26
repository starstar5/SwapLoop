<script setup lang="ts">
import ItemCover from '@/components/ItemCover.vue';
import { computed } from 'vue';
import {
  Connection,
  EditPen,
  Bottom,
  Top,
  Filter,
  Picture,
  Plus,
  Search,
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
  'clearFilters',
  'publish',
  'openItem',
  'editItem',
  'withdrawItem',
  'relistItem',
  'recommend',
  'loadMore',
]);
const searchShortcut = /Mac|iPhone|iPad/.test(navigator.platform) ? '⌘ K' : 'Ctrl K';
const groups = computed(() => props.categories.filter((c) => !c.parentId));
const activeGroup = computed(() => props.category(props.selectedCategory).parentId || props.selectedCategory);
const children = computed(() => props.categories.filter((c) => c.parentId === activeGroup.value));
const hasFilters = computed(() =>
  Boolean(props.search || props.selectedCategory !== 'all' || props.categoryScope === 'wish'),
);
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
      <h1 class="page-title">{{ $route.meta.label }}</h1>
      <label class="search-box">
        <el-icon><Search /></el-icon>
        <input type="search" :value="search" placeholder="搜索物品名称" maxlength="80"
          :aria-label="'搜索物品，按 ' + searchShortcut + ' 聚焦'"
          @input="emit('update:search', ($event.target as HTMLInputElement).value)"
          @keydown.esc="emit('update:search', '')" />
        <kbd v-if="!search">{{ searchShortcut }}</kbd>
      </label>
      <el-button type="primary" size="large" @click="emit('publish')"
        ><el-icon><Plus /></el-icon>发布闲置</el-button
      >
    </div>
    <div class="market-filterbar">
      <div class="market-filters">
        <button
          type="button"
          :class="['market-tab', statusFilter === 'available' && 'market-tab-active']"
          :aria-pressed="statusFilter === 'available'"
          @click="emit('update:statusFilter', 'available')"
        >
          全部好物<span class="tab-quantity">{{ remoteItemsTotal }}</span></button
        ><button
          type="button"
          :class="['market-tab', statusFilter === 'matching' && 'market-tab-active']"
          :aria-pressed="statusFilter === 'matching'"
          @click="emit('update:statusFilter', 'matching')"
        >
          他人闲置</button
        ><button
          type="button"
          :class="['market-tab', statusFilter === 'mine' && 'market-tab-active']"
          :aria-pressed="statusFilter === 'mine'"
          @click="emit('update:statusFilter', 'mine')"
        >
          我的闲置<span v-if="remoteMineTotal" class="tab-quantity">{{ remoteMineTotal }}</span>
        </button>
      </div>
      <div class="filter-actions">
        <el-select
          :model-value="sortBy"
          class="sort-select"
          aria-label="物品排序"
          @update:model-value="emit('update:sortBy', $event)"
          ><el-option label="最近发布" value="recent" /><el-option
            label="估值由低到高"
            value="value-low" /><el-option label="估值由高到低" value="value-high"
        /></el-select>
      </div>
    </div>
    <div class="category-row">
      <button
        type="button"
        :class="['category-chip', selectedCategory === 'all' && 'category-selected']"
        :aria-pressed="selectedCategory === 'all'"
        @click="emit('update:selectedCategory', 'all')"
      >
        {{ categoryScope === 'item' ? '全部分类' : '全部心愿类别' }}</button
      ><button
        v-for="cat in groups"
        :key="cat.id"
        type="button"
        :class="['category-chip', activeGroup === cat.id && 'category-selected']"
        :aria-pressed="activeGroup === cat.id"
        @click="emit('update:selectedCategory', selectedCategory === cat.id ? 'all' : cat.id)"
      >
        {{ cat.label }}</button
      ><button
        type="button"
        :class="['category-more', categoryScope === 'wish' && 'category-more-active']"
        :aria-pressed="categoryScope === 'wish'"
        @click="emit('update:categoryScope', categoryScope === 'wish' ? 'item' : 'wish')"
      >
        <span class="el-icon"><Filter /></span>{{ categoryScope === 'wish' ? '切回物品类别' : '按心愿筛选' }}
      </button>
    </div>
    <div v-if="children.length" class="category-row category-children" role="group" aria-label="子类筛选">
      <button v-for="option in [{ id: activeGroup, label: '全部' + category(activeGroup).label }, ...children]"
        :key="option.id" type="button" class="category-chip"
        :class="{ 'category-selected': selectedCategory === option.id }"
        :aria-pressed="selectedCategory === option.id" @click="emit('update:selectedCategory', option.id)">
        {{ option.label }}
      </button>
    </div>
    <div v-if="remoteItemsLoading || hasFilters" class="results-toolbar" aria-live="polite">
      <span
        ><template v-if="remoteItemsLoading">正在查找物品…</template
        ><template v-else
          >当前显示 <strong>{{ items.length }}</strong> 件好物</template
        ></span
      >
      <button v-if="hasFilters" type="button" class="clear-active-filters" @click="emit('clearFilters')">
        清除筛选
      </button>
    </div>
    <div class="item-grid">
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
          <div class="item-heading">
            <h3><button type="button" @click="emit('openItem', item)">{{ item.name }}</button></h3>
            <span>估值 <strong>{{ money(item.value) }}</strong></span>
          </div>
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
          <div class="item-card-footer">
            <div class="seller-info">
              <span :class="['avatar', 'avatar-' + (user(item.owner).color || 'slate'), 'avatar-small']">{{
                user(item.owner).glyph
              }}</span
              ><span>{{ user(item.owner).name }}{{ item.owner === actor.id ? ' · 我' : '' }}</span>
            </div>
            <span class="item-time">{{ itemAge(item.createdAt) }}</span>
          </div>
          <div v-if="item.owner === actor.id && ['available', 'withdrawn'].includes(item.status)"
            class="owner-actions" role="group" :aria-label="item.name + '的管理操作'">
            <el-button :icon="EditPen" @click="emit('editItem', item)">编辑</el-button>
            <template v-if="item.status === 'available'">
              <el-button type="primary" @click="emit('recommend', item)">匹配建议</el-button>
              <el-button text type="danger" :icon="Bottom" @click="emit('withdrawItem', item)">下架</el-button>
            </template>
            <el-button v-else type="primary" :icon="Top" @click="emit('relistItem', item.id)">重新上架</el-button>
          </div>
        </div>
      </article>
    </div>
    <div v-if="!items.length && !remoteItemsLoading" class="empty-state">
      <span class="empty-state-icon"
        ><span class="el-icon"><Search /></span
      ></span>
      <h3>{{ hasFilters ? '没有符合条件的物品' : statusFilter === 'mine' ? '你还没有发布闲置' : '暂时没有物品' }}</h3>
      <p>{{ hasFilters ? '试试其他类别或关键词。' : '发布一件闲置，让同学看到你的交换心愿。' }}</p>
      <el-button v-if="!hasFilters && statusFilter !== 'available'" @click="emit('update:statusFilter', 'available')">查看全部好物</el-button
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
.market-intro, .item-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.market-intro .search-box {
  flex: 1;
  min-width: 0;
  max-width: 560px;
  height: 44px;
  padding: 0 14px;
  border-radius: 5px;
  font-size: 18px;
  color: var(--muted);
  input { font-size: 15px; }
  kbd { font-size: 12px; color: var(--muted); }
}
.market-intro .el-button {
  height: 44px;
  font-weight: 600;
  font-size: 15px;
  .el-icon { margin-right: 6px; }
}
.item-card-placeholder .el-icon { font-size: 26px; }
.market-intro .el-button {
  background: var(--accent);
  border-color: var(--accent);
  &:hover { background: #903921; }
}
.market-filters {
  overflow-x: auto;
  max-width: 100%;
}
.market-tab {
  color: var(--muted);
  font-size: 15px;
  &-active { color: var(--primary); }
  &-active::after { height: 3px; background: var(--accent); bottom: 0; }
}
.tab-quantity { font-size: 11px; }
.category-row .category-chip {
  border-radius: 4px;
  padding-inline: 14px;
  &.category-selected {
    background: var(--primary);
    border-color: var(--primary);
    color: white;
  }
}
.category-more-active { color: var(--primary); font-weight: 600; }
.results-toolbar { margin-bottom: 10px; }
.clear-active-filters { font-size: 13px; color: var(--primary); }
.item-heading {
  flex-wrap: wrap;
  gap: 4px 10px;
  h3 {
    min-width: 0;
    margin: 0;
    font-size: 18px;
    button {
      display: block;
      max-width: 100%;
      background: none;
      padding: 0;
      border: none;
      font: inherit;
      text-align: left;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      &:hover { color: var(--primary); }
    }
  }
  > span { color: var(--muted); font-size: 12px; }
  strong { color: var(--accent); font-size: 18px; }
}
.item-card .wish-line {
  gap: 6px;
  flex-wrap: wrap;
  padding-block: 10px 12px;
  .wish-label { color: var(--muted); font-size: 14px; }
  .el-tag {
    height: 24px;
    font-size: 13px;
    background: #f1f3f5;
    border: none;
    color: var(--primary);
    border-radius: 3px;
  }
}
.item-card-footer {
  gap: 8px;
  min-height: 46px;
  .item-time { flex-shrink: 0; font-size: 13px; }
}
.seller-info span:last-child {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.owner-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 0 14px;
  border-top: 1px solid var(--line);
  .el-button {
    height: 38px;
    margin: 0;
    padding-inline: 10px;
    min-width: 0;
    font-size: 14px;
    flex: 1;
    &.el-button--primary { flex: 1.4; }
    &.is-text { flex: none; padding-inline: 6px; color: var(--accent); }
    &.is-text:hover { background: #faeee9; }
  }
}
@media (max-width: 800px) {
  .market-section .market-filterbar { gap: 12px; padding-top: 0; margin-top: 10px; }
  .filter-actions { justify-content: flex-end; }
  .market-tab { font-size: 14px; }
  .category-row .category-chip { padding-inline: 11px; }
}
@media (max-width: 560px) {
  .market-intro { flex-wrap: wrap; }
  .filter-actions :deep(.el-select__wrapper) { min-height: 36px; }
  .market-intro .search-box { order: 1; flex-basis: 100%; }
  .market-intro .el-button { padding-inline: 12px; }
  .market-intro .search-box { padding-inline: 10px; }
}
</style>
