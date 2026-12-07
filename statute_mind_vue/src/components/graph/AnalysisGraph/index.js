import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { GRAPH_COLS, GRAPH_EDGES, buildNodes } from '@/utils/graph'

const props = defineProps({
  judgment: { type: Object, required: true },
  selected: { type: String, default: '' }
})
defineEmits(['select'])

const canvasEl = ref(null)
const svgEl = ref(null)
const nodeEls = {}
const edges = ref([]) // [{ d, delay }]
const vb = ref('0 0 0 0')

const nodes = computed(() => buildNodes(props.judgment))
const node = id => nodes.value[id]

/** 量测节点锚点，生成 SVG 贝塞尔连线（列间水平距离过小时跳过） */
function draw(){
  const canvas = canvasEl.value, svg = svgEl.value
  if(!canvas || !svg) return
  const w = canvas.offsetWidth, h = canvas.offsetHeight
  if(!w || !h){ edges.value = []; return }
  vb.value = `0 0 ${w} ${h}`
  const cr = canvas.getBoundingClientRect()
  const pt = (el, side) => {
    const r = el.getBoundingClientRect()
    return { x: (side === 'r' ? r.right : r.left) - cr.left, y: r.top + r.height / 2 - cr.top }
  }
  const list = []
  GRAPH_EDGES.forEach(([a, b], i) => {
    const ea = nodeEls[a], eb = nodeEls[b]
    if(!ea || !eb) return
    const p1 = pt(ea, 'r'), p2 = pt(eb, 'l')
    if(p2.x - p1.x < 8) return
    const dx = Math.max(28, (p2.x - p1.x) / 2)
    list.push({
      d: `M${p1.x},${p1.y} C${p1.x + dx},${p1.y} ${p2.x - dx},${p2.y} ${p2.x - 4},${p2.y}`,
      delay: .12 + i * .09
    })
  })
  edges.value = list
}

const queueDraw = () => nextTick(() => requestAnimationFrame(draw))

let rsz = null
const onResize = () => { clearTimeout(rsz); rsz = setTimeout(draw, 120) }

onMounted(() => {
  queueDraw()
  window.addEventListener('resize', onResize)
  if(document.fonts?.ready) document.fonts.ready.then(() => { if(canvasEl.value?.isConnected) draw() })
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  clearTimeout(rsz)
})

// 判定切换：:key 重建子树重放入场动画后重算连线
watch(() => props.judgment, queueDraw)
