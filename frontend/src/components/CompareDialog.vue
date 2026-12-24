<script setup lang="ts">
import { computed } from 'vue';
import { ArrowRight, Connection, Check, Clock } from '@element-plus/icons-vue';
const props = defineProps<{ results: any[]; state: any }>();
defineEmits(['close']);
const two = computed(() => props.results.find((entry) => entry.mode === 2));
const three = computed(() => props.results.find((entry) => entry.mode === 3));
const gain = computed(() => Math.max(0, three.value.total - two.value.total));
</script>

<template><el-dialog :model-value="true" append-to-body width="min(565px, calc(100vw - 28px))" @close="$emit('close')"><div class="compare-dialog"><div class="dialog-eyebrow">SIDE-BY-SIDE RESULTS</div><h2>多一段循环，能多连起多少心愿？</h2><p>对同一批 {{ two.count }} 件尚未完成交换的物品，分别运行匹配规则。</p><div class="comparison-card-grid"><div v-for="result in results" :key="result.mode" class="comparison-card"><span class="comparison-mode"><span class="el-icon"><component :is="result.mode === 2 ? Connection : Connection" /></span>{{ result.mode === 2 ? '仅双人匹配' : '允许三人循环' }}</span><div class="comparison-value">{{ result.total }}<span> 件物品</span></div><el-progress :percentage="result.count ? Math.round(result.total / result.count * 100) : 0" :show-text="false" /><span class="comparison-sub">{{ result.pairs }} 组双人互换 · {{ result.triples }} 组三人循环</span><span class="comparison-time"><span class="el-icon"><Clock /></span>{{ result.ms.toFixed(2) }} ms</span></div></div><div class="comparison-insight"><strong>{{ gain ? `允许三人循环，多匹配到 ${gain} 件物品` : '这批物品目前没有额外可匹配的三人组合' }}</strong><span>两种模式使用同一批样例、10% 价差规则和双人优先顺序。</span></div><div class="dialog-footer"><el-button @click="$emit('close')">返回物品大厅</el-button></div></div></el-dialog></template>
