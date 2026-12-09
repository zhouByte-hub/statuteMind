<template>
  <BaseEdge
    :id="id" :path="path" :marker-end="markerEnd"
    class="wf-edge" :class="{ active: data?.active, done: data?.done }"
  />
  <EdgeLabelRenderer>
    <button
      v-if="selected"
      class="edel" aria-label="删除连线" title="删除连线"
      :style="{ transform: `translate(-50%,-50%) translate(${mid.x}px,${mid.y}px)` }"
      @click="emit('remove')"
    >
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18" /></svg>
    </button>
  </EdgeLabelRenderer>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
