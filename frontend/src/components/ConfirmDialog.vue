<script setup lang="ts">
interface Confirmation {
  kind: 'withdraw' | 'image-delete' | 'reject' | 'receive' | 'hide-record';
  item?: { name: string };
}
const props = defineProps<{ state: Confirmation }>();
const emit = defineEmits(['cancel', 'confirm']);
const messages = {
  withdraw: [
    '要下架这件闲置吗？',
    '下架后「' + props.state.item?.name + '」会从大厅移除，可在我的闲置中重新上架。',
    '确认下架',
  ],
  'image-delete': ['删除这张照片？', '删除后无法恢复，剩余照片中的第一张将成为封面。', '删除照片'],
  reject: ['拒绝这项交换方案？', '原方案会结束，系统会为释放的物品重新寻找合适的组合。', '确认拒绝'],
  receive: [
    '确认已经收到交换物品？',
    '请先核对收到的物品。所有参与者分别确认收货后，整笔交换才会完成。',
    '确认已收货',
  ],
  'hide-record': [
    '从我的列表移除这条记录？',
    '此操作只在当前浏览器隐藏这条记录，不会撤回方案、取消订单或删除服务端的决策日志。之后可在「交换记录」的「已隐藏记录」中恢复。',
    '从列表移除',
  ],
};
const [title, text, action] = messages[props.state.kind];
</script>
<template>
  <el-dialog
    :title="title"
    :model-value="true"
    append-to-body
    width="min(390px, calc(100vw - 32px))"
    @close="emit('cancel')"
  >
    <p style="margin: 0; line-height: 1.75; overflow-wrap: anywhere">{{ text }}</p>
    <template #footer>
      <el-button @click="emit('cancel')">取消</el-button>
      <el-button :type="state.kind === 'receive' ? 'primary' : 'danger'" @click="emit('confirm')">{{
        action
      }}</el-button>
    </template>
  </el-dialog>
</template>
