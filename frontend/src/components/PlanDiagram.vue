<script setup lang="ts">
import ItemCover from '@/components/ItemCover.vue';
import { ArrowDown, ArrowRight } from '@element-plus/icons-vue';
import { userById } from '@/domain/serverAdapter';
const props = defineProps<{
  plan: any;
  actorId: string;
  state: any;
  money: (value: number) => string;
  category: (id: string) => any;
}>();
function person(id: string) {
  return userById[id] || { name: '同学', glyph: '?', color: 'slate' };
}
</script>

<template>
  <div class="plan-diagram" aria-label="物品交接方向">
    <div v-for="(entry, index) in plan.entries" :key="entry.itemId" class="transfer-row">
      <span class="transfer-step">{{ String(Number(index) + 1).padStart(2, '0') }}</span>
      <div class="transfer-object">
        <ItemCover v-if="entry.cover" :address="entry.cover" alt="" /><span v-else class="transfer-image photo-placeholder"
          >暂无照片</span
        >
        <div>
          <strong>{{ entry.itemName }}</strong
          ><span
            ><template v-if="entry.category">{{ category(entry.category)?.label }} · </template
            >{{ money(entry.value) }}</span
          >
        </div>
      </div>
      <span class="transfer-owner"
        ><span :class="['avatar', 'avatar-' + person(entry.owner).color, 'avatar-xs']">{{
          person(entry.owner).glyph
        }}</span
        >{{ person(entry.owner).name }}</span
      ><span class="el-icon transfer-arrow"><ArrowRight /></span
      ><span class="transfer-destination"
        ><span :class="['avatar', 'avatar-' + person(entry.giveTo).color, 'avatar-xs']">{{
          person(entry.giveTo).glyph
        }}</span
        >交给 {{ person(entry.giveTo).name }}</span
      ><span :class="['transfer-self-badge', entry.owner === actorId && 'transfer-own']">{{
        entry.owner === actorId ? '这是我的物品' : person(entry.owner).name + '的物品'
      }}</span
      ><span class="receive-condition"
        ><span class="el-icon"><ArrowDown /></span>从 {{ person(entry.receiveFrom).name }} 领取</span
      >
    </div>
  </div>
</template>
