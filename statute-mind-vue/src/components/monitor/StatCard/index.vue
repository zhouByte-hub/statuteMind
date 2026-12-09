<template>
  <div class="mcard" :class="status" role="status">
    <div class="top">
      <span class="lb">{{ label }}</span>
      <span v-if="tag" class="tg">{{ tag }}</span>
    </div>
    <span class="val num-tab">{{ value }}<small v-if="unit">{{ unit }}</small></span>
    <span class="sub" :title="sub">{{ sub }}</span>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
