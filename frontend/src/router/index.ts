import { createRouter, createWebHistory } from 'vue-router';

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', redirect: '/market' },
    { path: '/market', component: () => import('@/views/MarketView.vue'), meta: { label: '物品大厅' } },
    { path: '/plans', component: () => import('@/views/PlansView.vue'), meta: { label: '我的方案' } },
    { path: '/orders', component: () => import('@/views/OrdersView.vue'), meta: { label: '交换订单' } },
    { path: '/decisions', component: () => import('@/views/DecisionsView.vue'), meta: { label: '决策记录' } },
    { path: '/:pathMatch(.*)*', redirect: '/market' },
  ],
});

export default router;
