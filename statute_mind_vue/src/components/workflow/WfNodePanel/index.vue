<template>
  <aside class="panel" aria-label="节点库">
    <h2>节点库</h2>
    <p class="hint">拖入画布或点击添加</p>
    <section v-for="g in NODE_GROUPS" :key="g.key">
      <h3>{{ g.label }}</h3>
      <button
        v-for="t in g.types" :key="t" class="item" draggable="true"
        @dragstart="e => onDragStart(e, t)" @click="$emit('add', t)"
        :title="NODE_TYPES[t].desc"
      >
        <i class="ico" :style="{ color: NODE_TYPES[t].color, background: NODE_TYPES[t].color + '1A' }">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" v-html="NODE_TYPES[t].icon" />
        </i>
        <span class="txt">
          <b>{{ NODE_TYPES[t].label }}</b>
          <em>{{ NODE_TYPES[t].desc }}</em>
        </span>
      </button>
    </section>
  </aside>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
