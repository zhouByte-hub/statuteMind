<template>
  <header class="top">
    <RouterLink class="brand" :to="{ name: 'search' }" aria-label="statuteMind 首页">
      <BrandMark :size="26" />
      Statute<em>Mind</em>
    </RouterLink>
    <nav aria-label="模式导航">
      <RouterLink
        v-for="n in NAVS" :key="n.name" :to="{ name: n.name }"
        :class="{ on: isOn(n.name) }"
      >{{ n.label }}</RouterLink>
    </nav>
    <span class="env" title="当前为演示数据，不构成法律意见"><i />演示数据</span>
  </header>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
