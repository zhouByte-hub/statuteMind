<template>
  <div class="donut">
    <svg :width="size" :height="size" viewBox="0 0 130 130" role="img" aria-label="状态分布环形图">
      <circle cx="65" cy="65" :r="R" fill="none" stroke="var(--gray)" stroke-width="15" />
      <circle
        v-for="a in arcs" :key="a.label" cx="65" cy="65" :r="R" fill="none"
        :stroke="a.color" stroke-width="15" stroke-linecap="butt"
        :stroke-dasharray="`${a.dash} ${C - a.dash}`" :stroke-dashoffset="a.offset"
        transform="rotate(-90 65 65)"
      />
      <text x="65" y="62" text-anchor="middle" class="cval num-tab">{{ total }}</text>
      <text x="65" y="78" text-anchor="middle" class="clabel">{{ centerLabel }}</text>
    </svg>
    <ul class="legend">
      <li v-for="i in items" :key="i.label">
        <i :style="{ background: i.color }" />
        <span>{{ i.label }}</span>
        <b class="num-tab">{{ i.value }}</b>
        <em class="num-tab">{{ total ? Math.round(i.value / total * 100) : 0 }}%</em>
      </li>
    </ul>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
