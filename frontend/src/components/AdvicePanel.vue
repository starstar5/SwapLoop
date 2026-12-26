<script setup lang="ts">
import { computed } from 'vue';
import { ArrowRight } from '@element-plus/icons-vue';
import type { AdviceDto } from '@/api/types';
import type { Category } from '@/domain/serverAdapter';

const props = defineProps<{
  item: { name: string; value: number; wishes: string[] };
  advice: AdviceDto;
  categories: Category[];
  money: (value: number) => string;
  busy: boolean;
  acceptingId: string;
}>();
type Suggestion = AdviceDto['suggestions'][number];
defineEmits<{ preview: [suggestion: Suggestion]; accept: [suggestion: Suggestion] }>();

const wishes = computed(() => props.item.wishes
  .map(id => props.categories.find(c => c.id === id)?.label)
  .filter(Boolean).join('、'));
const reason = computed(() => {
  const { reasonCode, filters } = props.advice;
  switch (reasonCode) {
    case 'READY': return '已找到可行的交换组合，等待系统自动匹配即可。';
    case 'NO_CATEGORY': return '目前其他人发布的物品中，还没有你想换的类别。';
    case 'PRICE_GAP': return `有 ${filters.overBudget} 件物品符合你的心愿，但估值差都超过了 10%。`;
    case 'NO_CYCLE': return `有 ${filters.eligible} 件物品符合你的要求，但暂时无法组成新的双人或三人交换。`;
    default: return props.advice.reason;
  }
});
const suggestions = computed(() => props.advice.suggestions.map(option => ({
  option,
  category: props.categories.find(c => c.remoteId === option.categoryId)?.label,
})));
const canAccept = computed(() => suggestions.value.some(({ option, category }) => category && option.type === 'ADD_CATEGORY'));
</script>

<template>
  <section class="advice-panel">
    <header>
      <h3>{{ item.name }}</h3>
      <span>估值 {{ money(item.value) }}</span>
    </header>
    <p v-if="wishes" class="current-wishes">想换 {{ wishes }}</p>
    <p class="reason">{{ reason }}</p>
    <h3 v-if="suggestions.length" class="suggestions-title">建议</h3>
    <article v-for="{ option, category } in suggestions" :key="option.candidateItemId">
      <div>
        <h4 v-if="!category">该类别已更新，请重新获取建议</h4>
        <h4 v-else-if="option.type === 'ADD_CATEGORY'">把「{{ category }}」加入心愿</h4>
        <h4 v-else>将估值从 {{ money(item.value) }} 调整到 {{ money(option.suggestedValueCents) }}</h4>
        <p v-if="category">
          {{ option.type === 'ADD_CATEGORY' ? '无需调整估值' : '请先核对物品的实际价值' }}，有机会达成{{ option.memberCount === 2 ? '双人互换' : '三人循环交换' }}。
        </p>
      </div>
      <div v-if="category" class="suggestion-actions">
        <el-button v-if="option.type === 'ADD_CATEGORY'" type="primary"
          :loading="acceptingId === option.candidateItemId" :disabled="busy"
          @click="$emit('accept', option)">采纳</el-button>
        <el-button :text="option.type === 'ADD_CATEGORY'" type="primary" :disabled="busy"
          @click="$emit('preview', option)">预览修改<el-icon><ArrowRight /></el-icon></el-button>
      </div>
    </article>
    <p v-if="canAccept" class="note">点击「采纳」会保留原有心愿，加入新类别并重新匹配。预览不会保存修改。</p>
    <p v-else-if="suggestions.length" class="note">预览不会更改物品。确认保存后，系统会重新匹配。</p>
    <p v-else-if="advice.reasonCode !== 'READY'" class="note">暂时没有合适的调整建议。新物品上架后，系统会继续匹配。</p>
  </section>
</template>

<style scoped lang="scss">
:global(.el-dialog.advice-dialog) {
  padding: clamp(18px, 4vw, 26px);
  border-radius: 8px;
  max-height: 90dvh;
  overflow-y: auto;
  height: fit-content;
  margin: auto;
}
:global(.advice-dialog .el-dialog__title) {
  color: var(--ink);
  font-size: 22px;
  font-weight: 650;
}
.advice-panel {
  font-size: 15px;
  line-height: 1.65;
  color: var(--ink);
  overflow-wrap: anywhere;
  header, article {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    border-top: 1px solid var(--line);
    padding-top: 18px;
  }
  header span { white-space: nowrap; font-weight: 550; }
  h3, h4, p { margin: 0; }
  h3 { font-size: 19px; }
  h4 { font-size: 17px; }
  .current-wishes, article p { color: var(--muted); font-size: 14px; margin-top: 5px; }
  .reason { margin-top: 16px; }
  .suggestions-title {
    display: flex;
    align-items: center;
    gap: 10px;
    margin-top: 18px;
    color: var(--muted);
    font-size: 14px;
    font-weight: 550;
    &::after { content: ''; flex: 1; height: 1px; background: var(--line); }
  }
  .suggestions-title + article { border-top: 0; margin-top: 0; padding-top: 10px; }
  article { margin-top: 18px; padding-bottom: 6px; }
  .suggestion-actions { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
  .el-button { min-height: 40px; margin: 0; padding-inline: 12px; }
  .el-icon { margin-left: 6px; }
  .note { color: var(--muted); font-size: 14px; margin-top: 14px; }
}
@media (max-width: 520px) {
  .advice-panel article { flex-direction: column; align-items: stretch; }
  .advice-panel header { flex-wrap: wrap; gap: 4px 12px; }
  .suggestion-actions .el-button { flex: 1; }
}
</style>
