<template>
  <div class="chips" :class="{ start: align === 'start' }" :aria-label="label || undefined">
    <span v-if="label" class="chipLabel">{{ label }}</span>
    <button
      v-for="it in items" :key="it.value" class="chip"
      :class="{ on: it.active }" :aria-pressed="it.active"
      @click="$emit('select', it)"
    >{{ it.label }}<span v-if="it.count != null" class="n num-tab">{{ it.count }}</span></button>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
