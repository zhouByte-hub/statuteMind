import { computed, onBeforeUnmount, onMounted, ref, useId } from 'vue'

/**
 * 轻量实时折线图（SVG 手绘，支持多序列与 null 断点）。
 * props:
 *  - series: [{ name, color, points: number[] }]，null 值断线
 *  - unit / height / max: 纵轴单位、高度、纵轴上限（缺省自适应）
 *  - threshold / thresholdLabel: 阈值虚线及其标注
 *  - xLabels: 横轴两端文案（如 ['60 秒前', '现在']）
 * 宽度按容器实测像素绘制，避免 viewBox 拉伸导致文字变形。
 */
const props = defineProps({
  series: { type: Array, default: () => [] },
  unit: { type: String, default: '' },
  height: { type: Number, default: 150 },
  max: { type: Number, default: 0 },
  threshold: { type: Number, default: 0 },
  thresholdLabel: { type: String, default: '' },
  xLabels: { type: Array, default: () => [] }
})

const uid = useId()
const wrap = ref(null)
const W = ref(520)
let ro = null

onMounted(() => {
  if(!wrap.value) return
  const sync = () => { W.value = Math.max(260, Math.round(wrap.value.clientWidth)) }
  sync()
  ro = new ResizeObserver(sync)
  ro.observe(wrap.value)
})
onBeforeUnmount(() => ro?.disconnect())

const H = computed(() => props.height)
const PAD = { l: 42, r: 12, t: 14, b: 22 }

const n = computed(() => Math.max(...props.series.map(s => s.points.length), 2))

const yMax = computed(() => {
  if(props.max) return props.max
  let m = 0
  for(const s of props.series) for(const v of s.points) if(v != null && v > m) m = v
  if(props.threshold > m) m = props.threshold
  return m <= 0 ? 1 : m * 1.15
})

function x(i){ return PAD.l + i / (n.value - 1) * (W.value - PAD.l - PAD.r) }
function y(v){ return PAD.t + (1 - v / yMax.value) * (H.value - PAD.t - PAD.b) }

/** 一条序列：按 null 断点切成多段，分别生成折线与面积路径，并给出末端点与峰值 */
const lines = computed(() => props.series.map(s => {
  const runs = []
  let cur = null
  s.points.forEach((v, i) => {
    if(v == null){ cur = null; return }
    if(!cur){ cur = []; runs.push(cur) }
    cur.push({ x: x(i), y: y(v) })
  })
  const base = H.value - PAD.b
  let dot = null
  for(let i = s.points.length - 1; i >= 0; i--){
    if(s.points[i] != null){ dot = { x: x(i), y: y(s.points[i]), v: s.points[i] }; break }
  }
  const peak = s.points.reduce((m, v) => v != null && v > m ? v : m, null)
  return {
    name: s.name,
    color: s.color,
    dot, peak,
    line: runs.map(r => r.map((p, i) => (i ? 'L' : 'M') + p.x.toFixed(1) + ' ' + p.y.toFixed(1)).join(' ')),
    area: runs.filter(r => r.length > 1).map(r =>
      `M${r[0].x.toFixed(1)} ${base} ` + r.map(p => `L${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ') + ` L${r[r.length - 1].x.toFixed(1)} ${base} Z`)
  }
}))

const hasData = computed(() => lines.value.some(l => l.dot))
const thY = computed(() => props.threshold > 0 && props.threshold <= yMax.value ? y(props.threshold) : null)
const yTicks = computed(() => [1, .5, 0].map(f => ({ y: y(yMax.value * f), label: fmt(yMax.value * f) })))

function fmt(v){
  if(!props.unit) return Math.round(v)
  if(v >= 1e6) return (v / 1e6).toFixed(1) + 'M'
  if(v >= 1e3) return (v / 1e3).toFixed(1) + 'k'
  return +v.toFixed(1)
}
const fmtDot = v => v >= 1e3 ? (v / 1e3).toFixed(1) + 'k' : +v.toFixed(1)
