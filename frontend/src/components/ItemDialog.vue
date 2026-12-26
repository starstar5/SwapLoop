<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ArrowRight, Close, Picture, Plus } from '@element-plus/icons-vue';
import { list } from '@/api/items';
import type { ItemDto } from '@/api/types';
import { categoryTree, normalizeWishes, userById, type Category } from '@/domain/serverAdapter';

const props = defineProps<{
  item: any;
  actorId: string;
  money: (value: number) => string;
  itemAge: (stamp: number) => string;
  category: (id: string) => any;
  categories: Category[];
  saving: boolean;
}>();
const emit = defineEmits(['close', 'save', 'edit', 'addWish', 'move-image', 'delete-image']);
const item = props.item;
const readonly = item.mode === 'view';
const own = item.owner === props.actorId;
const listings = ref<ItemDto[]>([]);
const listingError = ref(false);
onMounted(async () => {
  if (!readonly || own || item.status !== 'available') return;
  try {
    let page = 1;
    while (true) {
      const result = await list({ scope: 'mine', status: 'AVAILABLE', page, size: 100 });
      listings.value.push(...result.records.filter((entry) => entry.status === 'AVAILABLE'));
      if (page * result.size >= result.total || !result.records.length) break;
      page++;
    }
  } catch {
    listingError.value = true;
  }
});
const listingId = ref('');
const photoIndex = ref(0);
const selectedFiles = ref<File[]>([]);
const fileInput = ref<HTMLInputElement>();
const error = ref('');
const checking = ref(false);
const draft = reactive({
  name: item.name,
  value: item.value ? String(item.value / 100) : '',
  category: item.category,
  description: item.description,
  wishes: [...item.wishes] as string[],
});

const options = computed(() => categoryTree(props.categories));
const single = { emitPath: false };
const multiple = { emitPath: false, multiple: true, checkStrictly: true };
function updateWishes(value: unknown) {
  error.value = '';
  const ids = Array.isArray(value) ? value : [];
  const added = ids.find((id) => !draft.wishes.includes(id));
  const parent = props.categories.find((c) => c.id === added)?.parentId;
  // A newly selected leaf narrows a previous whole-group choice.
  draft.wishes = normalizeWishes(ids.filter((id) => id !== parent), props.categories);
}

async function selectFiles(event: Event) {
  const input = event.target as HTMLInputElement;
  const files = Array.from(input.files || []);
  input.value = '';
  if (!files.length) return;
  error.value = '';
  selectedFiles.value = [];
  if (files.length + (item.imageIds?.length || 0) > 5) {
    error.value = '每件物品最多上传 5 张照片。';
    return;
  }
  checking.value = true;
  try {
    for (const file of files) {
      if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type) || file.size > 5 * 1024 * 1024) {
        error.value = '请选择单张不超过 5 MiB 的 JPEG、PNG 或 WebP 照片。';
        return;
      }
      const bitmap = await createImageBitmap(file);
      const pixels = bitmap.width * bitmap.height;
      bitmap.close();
      if (pixels > 25_000_000) {
        error.value = '单张照片不能超过 2500 万像素。';
        return;
      }
    }
    selectedFiles.value = files;
  } catch {
    error.value = '照片无法读取，请重新选择。';
  } finally {
    checking.value = false;
  }
}

function submit() {
  if (props.saving || checking.value) return;
  if (!draft.name.trim() || !draft.category || !draft.wishes.length) {
    error.value = '请填写名称、选择物品类别和至少一个心愿类别。';
    return;
  }
  error.value = '';
  emit(
    'save',
    {
      ...draft,
      value: Math.round(Number(draft.value) * 100),
      photos: selectedFiles.value,
      rowVersion: item.rowVersion,
    },
    item.id,
  );
}
</script>

<template>
  <section class="listing-dialog">
    <div class="dialog-topline">
      <h2>{{ readonly ? item.name : item.id ? '修改物品与心愿' : '发布闲置' }}</h2>
      <button
        type="button"
        class="dialog-close item-dialog-close"
        aria-label="关闭"
        :disabled="saving"
        @click="emit('close')"
      >
        <el-icon><Close /></el-icon>
      </button>
    </div>
    <div v-if="readonly" class="item-view">
      <img
        v-if="item.photos?.[photoIndex]"
        :src="item.photos[photoIndex]"
        :alt="item.name"
        class="item-view-photo"
      />
      <div v-else class="item-view-photo photo-placeholder">
        <el-icon><Picture /></el-icon>{{ item.imageIds?.length ? '照片加载失败' : '暂无照片' }}
      </div>
      <div v-if="item.photos?.length > 1" class="item-photo-gallery">
        <button
          v-for="(source, index) in item.photos"
          :key="item.imageIds[index]"
          type="button"
          :class="{ 'item-photo-gallery-active': photoIndex === index }"
          :aria-label="'查看照片 ' + (Number(index) + 1)"
          @click="photoIndex = Number(index)"
        >
          <img v-if="source" :src="source" alt="" /><el-icon v-else><Picture /></el-icon>
        </button>
      </div>
      <div class="item-view-meta">
        <span>{{ category(item.category).label }}</span
        ><strong>估值 {{ money(item.value) }}</strong>
      </div>
      <p>{{ item.description || '发布者暂未补充说明。' }}</p>
      <div class="item-view-wishes">
        {{ own ? '我想换' : '想换'
        }}<el-tag v-for="wish in item.wishes" :key="wish" effect="plain">{{ category(wish).label }}</el-tag>
      </div>
      <div class="item-view-owner">
        <span class="avatar avatar-teal avatar-medium">{{
          userById[item.owner]?.glyph || item.ownerNickname?.slice(0, 1)
        }}</span>
        <span
          >{{ own ? '我发布的物品' : item.ownerNickname }}<small>{{ itemAge(item.createdAt) }}</small></span
        >
        <el-button
          v-if="own && ['available', 'withdrawn'].includes(item.status)"
          type="primary"
          @click="emit('edit', item)"
          >编辑我的物品</el-button
        >
      </div>
      <div v-if="!own && item.status === 'available'" class="item-wish-action">
        <label for="wish-listing">用哪件闲置换{{ category(item.category).label }}？</label>
        <div>
          <el-select id="wish-listing" v-model="listingId" placeholder="发布一件新闲置" clearable>
            <el-option v-for="entry in listings" :key="entry.id" :label="entry.title" :value="entry.id" />
          </el-select>
          <el-button type="primary" @click="emit('addWish', item, listingId)"
            >加入心愿<el-icon><ArrowRight /></el-icon
          ></el-button>
        </div>
        <small v-if="listingError" role="alert">暂时无法读取你的在架物品，请稍后再试。</small
        ><small>保存后，系统会根据该类别和估值匹配符合条件的物品。</small>
      </div>
    </div>
    <form v-else @submit.prevent="submit">
      <div class="form-grid">
        <label
          >物品名称<el-input v-model="draft.name" name="name" required maxlength="80" placeholder="例如，机械键盘"
        /></label>
        <label
          >物品类别
          <el-cascader v-model="draft.category" :options="options" :props="single" filterable clearable
            aria-label="物品类别" placeholder="选择大类和子类，或输入关键词" />
        </label>
        <label
          >估值（元）<el-input
            v-model="draft.value"
            name="value"
            type="number"
            required
            min="0.01"
            max="1000000"
            step="0.01"
            placeholder="100.00"
        /></label>
        <small>估值用于匹配，每位参与者的物品价差上限为 10%。</small>
      </div>
      <fieldset class="wish-picker">
        <legend>想换的类别（可多选）</legend>
        <el-cascader :model-value="draft.wishes" :options="options" :props="multiple"
          filterable clearable :show-all-levels="false" :reserve-keyword="false"
          aria-label="想换的类别" placeholder="搜索或选择想换的物品" @update:model-value="updateWishes" />
        <small>勾选大类可接受该类下的所有物品。只想换其中几种时，请勾选子类。</small>
      </fieldset>
      <label
        >物品说明（选填）<el-input
          v-model="draft.description"
          name="description"
          type="textarea"
          :rows="3"
          maxlength="1000"
          show-word-limit
          placeholder="描述成色、配件和使用情况"
      /></label>
      <div v-if="item.imageIds?.length" class="image-manager">
        <strong>已上传照片</strong><small>第一张是封面。排序和删除会立即保存。</small>
        <div v-for="(imageId, index) in item.imageIds" :key="imageId" class="image-manager-row">
          <img v-if="item.photos?.[index]" :src="item.photos[index]" alt="" /><el-icon v-else><Picture /></el-icon>
          <span>{{ index === 0 ? '封面' : '照片 ' + (Number(index) + 1) }}</span>
          <button type="button" :disabled="saving || index === 0" @click="emit('move-image', imageId, -1)">
            上移
          </button>
          <button
            type="button"
            :disabled="saving || index === item.imageIds.length - 1"
            @click="emit('move-image', imageId, 1)"
          >
            下移
          </button>
          <button
            type="button"
            :disabled="saving"
            class="image-manager-delete"
            @click="emit('delete-image', imageId)"
          >
            删除
          </button>
        </div>
      </div>
      <template v-if="(item.imageIds?.length || 0) < 5">
        <input
          ref="fileInput"
          type="file"
          accept="image/jpeg,image/png,image/webp"
          multiple
          hidden
          @change="selectFiles"
        />
        <button type="button" class="upload-zone" :disabled="checking || saving" @click="fileInput?.click()">
          <el-icon><Plus /></el-icon>
          <span
            >{{
              checking
                ? '正在检查照片…'
                : selectedFiles.length
                  ? '已选 ' + selectedFiles.length + ' 张，点击重选'
                  : '添加实物照片（选填）'
            }}
            <small>最多 5 张，单张 5 MiB 以内，支持 JPEG、PNG、WebP</small></span
          >
        </button>
        <button
          v-if="selectedFiles.length"
          type="button"
          class="clear-active-filters"
          :disabled="saving"
          @click="selectedFiles = []"
        >
          清除待上传照片
        </button>
      </template>
      <p v-if="error" class="wish-error" role="alert">{{ error }}</p>
      <div class="dialog-footer">
        <el-button :disabled="saving" @click="emit('close')">取消</el-button>
        <el-button type="primary" native-type="submit" :loading="saving" :disabled="checking">{{
          item.id ? '保存修改' : '发布闲置'
        }}</el-button>
      </div>
    </form>
  </section>
</template>

<style scoped lang="scss">
.listing-dialog {
  color: var(--ink);
  font-size: 14px;
  overflow-wrap: anywhere;
}
h2 {
  margin: 0 0 14px;
  font-size: 21px;
}
form,
label {
  display: grid;
  gap: 8px;
  min-width: 0;
}
form {
  gap: 18px;
}
.form-grid {
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: center;
}
small,
.upload-zone small,
.item-view-owner small {
  font-size: 12px;
  line-height: 1.6;
  color: var(--muted);
}
.image-manager-row,
.image-manager-row button,
.item-view-wishes,
.item-view-owner,
.item-view-meta,
.item-view p {
  font-size: 13px;
}
.image-manager-row button {
  min-height: 34px;
}
.el-cascader {
  width: 100%;
  min-width: 0;
}
.wish-picker small {
  display: block;
  margin-top: 6px;
}
.image-manager-row img {
  width: 44px;
  height: 44px;
}
.item-view p {
  white-space: pre-wrap;
}
.item-view-meta strong {
  color: var(--primary);
  font-size: 17px;
}
.dialog-footer {
  position: sticky;
  bottom: 0;
  padding-block: 12px;
  background: #fff;
  z-index: 2;
}
@media (max-width: 480px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
