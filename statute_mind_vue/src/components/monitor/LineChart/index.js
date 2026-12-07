import { computed } from 'vue'

/**
 * 轻量实时折线图（SVG 手绘，支持多序列与 null 断点）。
 * props:
 *  - series: [{ name, color, points: number[] }]，null 值断线
 *  - unit / height / max: 纵轴单位、高度、纵轴上限（缺省自适应）
 */
const props = defineProps({
  series: { type: Array, default: () => [] },
  unit: { type: String, default: '' },
  height: { type: Number, default: 130 },
  max: { type: Number, default: 0 }
})

const W = 520
const H = 130
const PAD_L = 40
const PAD_R = 10
const PAD_T = 12
const PAD_B = 18

const n = computed(() => Math.max(...props.series.map(s => s.points.length), 2))

const yMax = computed(() => {
  if(props.max) return props.max
  let m = 0
  for(const s of props.series) for(const v of s.points) if(v != null && v > m) m = v
  return m <= 0 ? 1 : m * 1.15
})

function x(i){ return PAD_L + i / (n.value - 1) * (W - PAD_L - PAD_R) }
function y(v){ return PAD_T + (1 - v / yMax.value) * (H - PAD_T - PAD_B) }

/** 一条序列的折线路径（null 断开成多段）+ 末端点 */
const lines = computed(() => props.series.map(s => {
  const segs = []
  let d = ''
  let prev = null
  s.points.forEach((v, i) => {
    if(v == null){ prev = null; return }
    d += (prev === null ? 'M' : 'L') + x(i).toFixed(1) + ' ' + y(v).toFixed(1)
    prev = v
  })
  if(d) segs.push(d)
  let dot = null
  for(let i = s.points.length - 1; i >= 0; i--){
    if(s.points[i] != null){ dot = { x: x(i), y: y(s.points[i]), v: s.points[i] }; break }
  }
  return { name: s.name, color: s.color, segs, dot }
}))

const yTicks = computed(() => [1, .5, 0].map(f => ({ y: y(yMax.value * f), label: fmt(yMax.value * f) })))

function fmt(v){
  if(!props.unit) return Math.round(v)
  if(v >= 1e6) return (v / 1e6).toFixed(1) + 'M'
  if(v >= 1e3) return (v / 1e3).toFixed(1) + 'k'
  return +v.toFixed(1)
}
const fmtDot = v => v >= 1e3 ? (v / 1e3).toFixed(1) + 'k' : +v.toFixed(1)
