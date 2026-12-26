<script setup lang="ts">
import ItemCover from '@/components/ItemCover.vue';
import { ArrowDown, ArrowRight, Picture } from '@element-plus/icons-vue';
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
        <ItemCover v-if="entry.cover" :address="entry.cover" alt="" /><span
          v-else class="photo-placeholder" role="img" aria-label="暂无照片">
          <el-icon><Picture /></el-icon>
        </span>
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

<style scoped lang="scss">
.plan-diagram {
  container-type: inline-size;
  margin-inline: clamp(10px, 1.5vw, 20px);
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--page);
}
.transfer-row {
  display: grid;
  grid-template-columns: 32px minmax(0, 1.65fr) 0.8fr 20px 1fr 0.9fr 1fr;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  font-size: 15px;
  color: var(--muted);
  overflow-wrap: anywhere;
  & + & { border-top: 1px solid var(--line); }
}
.transfer-step {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  background: white;
  border: 1px solid var(--line);
  border-radius: 7px;
  font-size: 13px;
  font-weight: 600;
}
.transfer-object, .transfer-owner, .transfer-destination, .receive-condition {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 8px;
}
.transfer-object {
  gap: 12px;
  > img, > .photo-placeholder {
    width: 56px;
    height: 56px;
    border-radius: 8px;
    object-fit: cover;
    flex: none;
    text-align: center;
  }
  .el-icon { font-size: 22px; }
  > div { display: grid; gap: 4px; min-width: 0; }
  strong { color: var(--ink); font-size: 16px; font-weight: 650; }
  span { color: var(--muted); font-size: 14px; }
}
.avatar { width: 32px; height: 32px; font-size: 13px; }
.transfer-arrow, .receive-condition { color: var(--primary); }
.transfer-self-badge {
  justify-self: start;
  font-size: 14px;
  padding: 4px 8px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: white;
}
.transfer-own { background: #edf1f5; color: var(--primary); }
@container (max-width: 920px) {
  .transfer-row {
    grid-template-columns: 30px minmax(0, 1.2fr) 1fr 1fr;
    gap: 8px 12px;
  }
  .transfer-owner, .transfer-arrow { display: none; }
  .transfer-step, .transfer-object { grid-row: span 2; }
  .transfer-self-badge { grid-area: 1 / 3 / 3 / 4; }
  .receive-condition { grid-column: 4; font-size: 14px; }
}
@container (max-width: 620px) {
  .transfer-row {
    grid-template-columns: 1fr 1fr;
    padding: 12px;
    gap: 8px;
    font-size: 14px;
  }
  .transfer-step { display: none; }
  .transfer-object { grid-area: 1 / 1 / 2 / 3; }
  .transfer-self-badge { grid-area: 2 / 1; font-size: 13px; }
  .transfer-destination { grid-area: 2 / 2; gap: 4px; }
  .receive-condition { grid-area: 3 / 1 / 4 / 3; }
  .avatar { width: 26px; height: 26px; }
}
</style>
