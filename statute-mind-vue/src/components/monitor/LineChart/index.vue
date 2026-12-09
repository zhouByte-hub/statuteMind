<template>
  <figure class="lchart">
    <div ref="wrap" class="plot">
      <svg :viewBox="`0 0 ${W} ${H}`" preserveAspectRatio="none" :style="{ height: H + 'px' }" role="img" :aria-label="series.map(s => s.name).join('、') + '趋势图'">
        <defs>
          <linearGradient v-for="(l, i) in lines" :id="`lg-${uid}-${i}`" :key="l.name" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0" :stop-color="l.color" stop-opacity=".22" />
            <stop offset="1" :stop-color="l.color" stop-opacity="0" />
          </linearGradient>
        </defs>

        <line v-for="(t, i) in yTicks" :key="i" :x1="PAD.l" :x2="W - PAD.r" :y1="t.y" :y2="t.y" class="grid" />
        <text v-for="(t, i) in yTicks" :key="'t' + i" :x="PAD.l - 6" :y="t.y + 3.5" class="ylabel">{{ t.label }}</text>

        <template v-if="thY != null">
          <line class="th" :x1="PAD.l" :x2="W - PAD.r" :y1="thY" :y2="thY" />
          <text class="thlabel" :x="W - PAD.r" :y="thY - 5">{{ thresholdLabel }}</text>
        </template>

        <g v-for="(l, i) in lines" :key="l.name">
          <path v-for="(d, j) in l.area" :key="'a' + j" :d="d" :fill="`url(#lg-${uid}-${i})`" />
          <path v-for="(d, j) in l.line" :key="'l' + j" :d="d" fill="none" :stroke="l.color" stroke-width="2" stroke-linejoin="round" stroke-linecap="round" vector-effect="non-scaling-stroke" />
          <circle v-if="l.dot" :cx="l.dot.x" :cy="l.dot.y" r="3.5" :fill="l.color" stroke="#fff" stroke-width="1.6" />
        </g>

        <text v-if="!hasData" :x="W / 2" :y="H / 2" class="nodata">暂无采样数据</text>
        <template v-if="xLabels.length">
          <text class="xlabel" :x="PAD.l" :y="H - 5">{{ xLabels[0] }}</text>
          <text v-if="xLabels.length > 1" class="xlabel" :x="W - PAD.r" :y="H - 5" text-anchor="end">{{ xLabels[1] }}</text>
        </template>
      </svg>
    </div>

    <figcaption class="legend">
      <span v-for="l in lines" :key="l.name" class="li">
        <i :style="{ background: l.color }" />{{ l.name }}
        <b v-if="l.dot" class="num-tab">{{ fmtDot(l.dot.v) }}{{ unit }}</b>
        <em v-if="l.peak != null" class="num-tab">峰值 {{ fmtDot(l.peak) }}{{ unit }}</em>
      </span>
    </figcaption>
  </figure>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
