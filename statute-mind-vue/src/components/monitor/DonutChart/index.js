import { computed } from 'vue'

/** 状态分布环形图（SVG 手绘） props: items [{label,value,color}]；centerValue 缺省显示总数 */
const props = defineProps({
  items: { type: Array, default: () => [] },
  size: { type: Number, default: 148 },
  centerLabel: { type: String, default: '总计' },
  centerValue: { type: [String, Number], default: null }
})

const total = computed(() => props.items.reduce((a, b) => a + b.value, 0))
const R = 54
const SW = 13
const C = 2 * Math.PI * R
const GAP = 2.5 // 多段之间留缝

const arcs = computed(() => {
  const shown = props.items.filter(i => i.value > 0)
  let acc = 0
  return shown.map(i => {
    const frac = total.value ? i.value / total.value : 0
    const dash = Math.max(0, frac * C - (shown.length > 1 ? GAP : 0))
    const a = { ...i, dash, offset: -(acc * C) }
    acc += frac
    return a
  })
})

const pct = v => total.value ? Math.round(v / total.value * 100) : 0
