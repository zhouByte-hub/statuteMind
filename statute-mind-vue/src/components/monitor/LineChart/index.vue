<template>
  <figure class="lchart">
    <svg :viewBox="`0 0 ${W} ${H}`" preserveAspectRatio="none" :style="{ height: height + 'px' }" role="img" :aria-label="series.map(s => s.name).join('、') + '趋势图'">
      <line v-for="(t, i) in yTicks" :key="i" :x1="PAD_L" :x2="W - PAD_R" :y1="t.y" :y2="t.y" class="grid" />
      <text v-for="(t, i) in yTicks" :key="'t' + i" :x="PAD_L - 5" :y="t.y + 3.5" class="ylabel">{{ t.label }}</text>
      <g v-for="l in lines" :key="l.name">
        <path v-for="(d, i) in l.segs" :key="i" :d="d" fill="none" :stroke="l.color" stroke-width="1.8" stroke-linejoin="round" stroke-linecap="round" vector-effect="non-scaling-stroke" />
        <circle v-if="l.dot" :cx="l.dot.x" :cy="l.dot.y" r="3" :fill="l.color" :stroke="'#fff'" stroke-width="1.2" />
      </g>
    </svg>
    <figcaption class="legend">
      <span v-for="l in lines" :key="l.name" class="li">
        <i :style="{ background: l.color }" />{{ l.name }}<b v-if="l.dot" class="num-tab">{{ fmtDot(l.dot.v) }}{{ unit }}</b>
      </span>
    </figcaption>
  </figure>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
