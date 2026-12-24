<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue';
import { loadPhoto } from '@/stores/exchange';

const props = defineProps<{ address: string; alt: string }>();
const image = ref<HTMLImageElement>();
const visible = ref(false);
const source = ref('');
const failed = ref(false);
let observer: IntersectionObserver | undefined;

onMounted(() => {
  if (!window.IntersectionObserver) {
    visible.value = true;
    return;
  }
  observer = new IntersectionObserver(([entry]) => {
    if (!entry.isIntersecting) return;
    visible.value = true;
    observer?.disconnect();
  }, { rootMargin: '180px' });
  observer.observe(image.value!);
});
onUnmounted(() => observer?.disconnect());

watch([visible, () => props.address], async ([show, address], _, cleanup) => {
  if (!show) return;
  let current = true;
  cleanup(() => { current = false; });
  failed.value = false;
  source.value = '';
  const url = await loadPhoto(address);
  if (current) {
    source.value = url;
    failed.value = !url;
  }
});
</script>

<template>
  <span v-if="failed" class="photo-placeholder">图片加载失败</span>
  <img v-else ref="image" :src="source || undefined" :alt="source ? alt : ''" />
</template>
