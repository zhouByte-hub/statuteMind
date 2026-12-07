import { createRouter, createWebHashHistory } from 'vue-router'

// 三视图 hash 路由；深链 ?q=（检索）与 ?j=（判断）由各视图监听 query 消费
const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', redirect: { name: 'search' } },
    { path: '/search', name: 'search', component: () => import('@/views/SearchView/index.vue') },
    { path: '/judge', name: 'judge', component: () => import('@/views/JudgeView/index.vue') },
    { path: '/library', name: 'library', component: () => import('@/views/LibraryView/index.vue') },
    { path: '/workflow', name: 'workflow', component: () => import('@/views/WorkflowHome/index.vue') },
    { path: '/workflow/:id', name: 'workflow-edit', component: () => import('@/views/WorkflowView/index.vue') },
    { path: '/monitor', name: 'monitor', component: () => import('@/views/MonitorView/index.vue') },
    { path: '/statute/:id', name: 'statute', component: () => import('@/views/StatuteView/index.vue') },
    { path: '/:pathMatch(.*)*', redirect: { name: 'search' } }
  ],
  scrollBehavior: () => ({ top: 0 })
})

export default router
