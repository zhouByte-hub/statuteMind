import { computed } from 'vue'

/** 状态分布环形图（SVG 手绘） props: items [{label,value,color}] */
const props = defineProps({
  items: { type: Array, default: () => [] },
  size: { type: Number, default: 150 },
  centerLabel: { type: String, default: '总计' }
})

const total = computed(() => props.items.reduce((a, b) => a + b.value, 0))
const R = 52
const C = 2 * Math.PI * R

const arcs = computed(() => {
  let acc = 0
  return props.items.filter(i => i.value > 0).map(i => {
    const frac = total.value ? i.value / total.value : 0
    const a = { ...i, dash: frac * C, offset: -acc * C }
    acc += frac
    return a
  })
})
