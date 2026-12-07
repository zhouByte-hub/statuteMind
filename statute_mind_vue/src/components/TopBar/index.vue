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

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
