<script setup lang="ts">
import { ArrowRight, Connection, CircleCheck, Document, Box, Plus, Goods } from '@element-plus/icons-vue';

defineEmits(['close', 'publish', 'plans']);
const steps = [
  {
    title: '发布闲置，写清楚想换什么',
    Icon: Goods,
    body: '填写物品名称、类别和估值，选择一个或多个心愿类别。可在物品说明里写明成色和配件情况。',
    tip: '手机随手拍即可。尽量拍清实物、配件和磨损。照片会保存在物品信息中，方便其他同学辨认。',
  },
  {
    title: '看清交接方向，再决定是否交换',
    Icon: Connection,
    body: '系统优先寻找双人互换。没有合适组合时会自动检查三人循环。匹配按每位同学的心愿和估值差筛选，每个人的价差须不超过 10%。',
    tip: '在「我的方案」中检查你交给谁、从谁手里收到什么。三人循环中，交出物品和领取物品的同学可以不同。',
  },
  {
    title: '每位参与者分别确认方案',
    Icon: CircleCheck,
    body: '方案生成后，物品暂时锁定。只有全员同意才会创建一笔待交接订单。有人拒绝时，原方案失效、物品释放，合适的新方案会重新生成。新方案需要大家重新确认。',
    tip: '被锁定的物品暂时不能修改或下架。点击右上角「我的」查看待回复的方案。',
  },
  {
    title: '约好时间地点，当面验货',
    Icon: Box,
    body: '在交换订单中填写校内公共地点和见面时间。参与者确认安排后，核对交接清单，检查实物与配件，再由每个人独立确认收货。',
    tip: '所有人都确认收到物品后，订单才会完成，交换物品统一标记为已交换。',
  },
];
</script>

<template>
  <section class="usage-content">
    <header class="usage-header">
      <span class="usage-header-icon"
        ><span class="el-icon"><Document /></span></span
      ><button type="button" class="dialog-close usage-close" aria-label="关闭使用指引" @click="$emit('close')">
        ×
      </button>
      <h2>易物圈使用指引</h2>
      <p>从发布一件闲置，到在校园里完成一次交换。</p>
    </header>
    <div class="usage-body">
      <ol class="usage-steps">
        <li v-for="step in steps" :key="step.title">
          <span class="usage-step-icon"
            ><span class="el-icon"><component :is="step.Icon" /></span
          ></span>
          <div>
            <h3>{{ step.title }}</h3>
            <p>{{ step.body }}</p>
            <p class="usage-tip">{{ step.tip }}</p>
          </div>
        </li>
      </ol>
      <section class="usage-faq">
        <h3>常见问题</h3>
        <el-collapse
          ><el-collapse-item title="一直没有找到合适的交换方案怎么办？" name="1"
            ><p>
              物品会继续保持在架。打开「我的闲置」中的「匹配建议」，点击「采纳」即可添加新心愿类别，也可预览后再保存。估值调整需手动确认。符合条件的新物品发布后，后端会重新运行匹配。个人相关的无解结果可在「我的」里的「交换记录」中查看。
            </p></el-collapse-item
          ><el-collapse-item title="怎样查看系统为什么生成这项方案？" name="2"
            ><p>
              打开「我的」里的「交换记录」查看当时的候选筛选、交换环数量、价差和搜索耗时。方案建议和运行统计也可在对应页面查看。
            </p></el-collapse-item
          ><el-collapse-item title="看到好物后，怎么表示自己感兴趣？" name="3"
            ><p>
              打开物品详情，选择自己要交出的现有物品，或发布一件新闲置并把对方物品的类别加入心愿，再保存。系统随后自动尝试匹配。
            </p></el-collapse-item
          ></el-collapse
        >
      </section>
    </div>
    <footer class="usage-footer">
      <el-button @click="$emit('plans')">查看我的方案</el-button
      ><el-button type="primary" @click="$emit('publish')"
        ><span class="el-icon"><Plus /></span>发布闲置<span class="el-icon"><ArrowRight /></span
      ></el-button>
    </footer>
  </section>
</template>
