<template>
  <div class="donut">
    <svg :width="size" :height="size" viewBox="0 0 140 140" role="img" aria-label="状态分布环形图">
      <circle cx="70" cy="70" :r="R" fill="none" class="track" :stroke-width="SW" />
      <circle
        v-for="a in arcs" :key="a.label" cx="70" cy="70" :r="R" fill="none"
        :stroke="a.color" :stroke-width="SW" stroke-linecap="butt"
        :stroke-dasharray="`${a.dash} ${C - a.dash}`" :stroke-dashoffset="a.offset"
        transform="rotate(-90 70 70)"
      />
      <text x="70" y="69" text-anchor="middle" class="cval num-tab">{{ centerValue ?? total }}</text>
      <text x="70" y="87" text-anchor="middle" class="clabel">{{ centerLabel }}</text>
    </svg>
    <ul class="legend">
      <li v-for="i in items" :key="i.label">
        <span class="nm"><i :style="{ background: i.color }" />{{ i.label }}</span>
        <span class="trk"><i :style="{ width: pct(i.value) + '%', background: i.color }" /></span>
        <b class="num-tab">{{ i.value }}</b>
        <em class="num-tab">{{ pct(i.value) }}%</em>
      </li>
    </ul>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
