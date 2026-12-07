<script setup>
import { useRoute } from 'vue-router'
import BrandMark from '@/components/BrandMark.vue'

const route = useRoute()
const NAVS = [
  { name: 'search', label: '法条检索' },
  { name: 'judge', label: '行为判断' },
  { name: 'library', label: '知识库' },
  { name: 'workflow', label: '工作流' },
  { name: 'monitor', label: '运行监控' }
]
</script>

<template>
  <header class="top">
    <RouterLink class="brand" :to="{ name: 'search' }" aria-label="statuteMind 首页">
      <BrandMark :size="24" />
      Statute<em>Mind</em>
    </RouterLink>
    <nav aria-label="模式导航">
      <RouterLink v-for="n in NAVS" :key="n.name" :to="{ name: n.name }" :class="{ on: route.name === n.name }">{{ n.label }}</RouterLink>
    </nav>
  </header>
</template>

<style scoped>
.top{position:sticky;top:0;z-index:100;flex:none;height:60px;display:flex;align-items:center;gap:28px;padding:0 28px;border-bottom:1px solid var(--line2);background:#fff}
.brand{display:inline-flex;align-items:center;gap:8px;text-decoration:none;color:var(--ink);font-weight:900;font-size:19px;white-space:nowrap}
.brand em{color:var(--blue);font-style:normal}
nav{display:flex;gap:26px}
nav a{font-size:14px;color:var(--ink2);text-decoration:none;padding:19px 2px 17px;border-bottom:2px solid transparent;transition:color .2s,border-color .2s;white-space:nowrap}
nav a:hover{color:var(--blue)}
nav a.on{color:var(--blue);font-weight:700;border-color:var(--blue)}
@media (max-width:760px){
  .top{padding:0 14px;gap:14px;overflow-x:auto;scrollbar-width:none}
  .top::-webkit-scrollbar{display:none}
  nav{gap:14px}
  nav a{padding:19px 0 17px;font-size:13px}
}
</style>
