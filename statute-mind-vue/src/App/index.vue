<template>
  <NConfigProvider :theme-overrides="themeOverrides">
    <NMessageProvider>
    <TopBar />
    <main>
      <RouterView v-slot="{ Component }">
        <Transition :name="tname">
          <component :is="Component" :key="route.name" />
        </Transition>
      </RouterView>
    </main>
    <SiteFooter />
    <AiLawyer />
    </NMessageProvider>
  </NConfigProvider>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>

<!-- 全局作用域：过渡类挂在各视图根元素上，scoped 会因作用域属性不匹配而失效 -->
<style src="./global.css"></style>
