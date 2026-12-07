<template>
  <div class="mcard" :class="{ warn: status === 'warn' }" role="status">
    <span class="lb">{{ label }}</span>
    <span class="val num-tab">{{ value }}<small v-if="unit">{{ unit }}</small></span>
    <span class="sub">{{ sub }}</span>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
