/**
 * 工作流首页：左侧行式流程列表（右上角新建按钮），右侧动态与推理观测。
 * 不设页内标题与分类筛选（顶部导航已表明页面语境）；右栏只放时间维度的
 * 动态事件与运行指标，与行内静态信息零重复。≤1200px 隐藏右栏，≤760px 行简化。
 * 视觉层基于 Naive UI：NButton / NPopconfirm / NTimeline / NTag / NEmpty / NMessage。
 */
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { NButton, NTag, NPopconfirm, NEmpty, NTimeline, NTimelineItem, useMessage } from 'naive-ui'
import { NODE_TYPES } from '@/workflow/registry'
import { loadStore, addFlow, removeFlow, setActive } from '@/workflow/storage'
import { monitor } from '@/monitor/metrics'

const router = useRouter()
const message = useMessage()
const store = loadStore()

/** 行式列表：按最近编辑倒序；预渲染一次 SVG 缩略图，模板直接取用 */
const flows = computed(() => [...store.flows]
  .sort((a, b) => (b.updatedAt || 0) - (a.updatedAt || 0))
  .map(f => ({ ...f, pv: preview(f) })))

/** 右栏最近动态：全部流程的编辑事件（运行明细单独进「运行记录」卡，避免同源重复） */
const events = computed(() => store.flows
  .map(f => ({ name: f.name, at: f.updatedAt || 0 }))
  .filter(e => e.at)
  .sort((a, b) => b.at - a.at)
  .slice(0, 8))

/** 右栏运行记录：工作流执行明细（状态/耗时/时间，最新在前） */
const runs = computed(() => monitor.tasks
  .filter(t => t.type === 'workflow')
  .slice(0, 8))

/** 右栏模型推理实测指标（与运行监控页同源：monitor.llm 滑动窗口） */
const llmStats = computed(() => {
  const L = monitor.llm
  if(!L.calls) return null
  const avg = a => Math.round(a.reduce((s, v) => s + v, 0) / a.length)
  return { calls: L.calls, ttft: avg(L.ttft), speed: avg(L.speed), outLen: avg(L.outLen) }
})

/** 运行状态 → NTag 类型与文案 */
const RUN_TYPE = { success: 'success', failed: 'error', skipped: 'default' }
const RUN_TXT = { success: '成功', failed: '失败', skipped: '跳过' }

/** 行内链路摘要：前 5 个节点名用 → 连接 */
function chain(f){
  const names = f.nodes.map(n => n.data?.name || NODE_TYPES[n.type]?.label || '?')
  return names.slice(0, 5).join(' → ') + (names.length > 5 ? ' …' : '')
}

function open(id){
  setActive(id)
  router.push({ name: 'workflow-edit', params: { id } })
}

function onAdd(){
  const f = addFlow()
  router.push({ name: 'workflow-edit', params: { id: f.id } })
}

/** 删除流程（NPopconfirm 确认后回调） */
function doDelete(f){
  removeFlow(f.id)
  message.success(`已删除流程「${f.name}」`)
}

/** 相对时间 */
function ago(ts){
  if(!ts) return ''
  const d = Date.now() - ts
  if(d < 60e3) return '刚刚'
  if(d < 3600e3) return Math.floor(d / 60e3) + ' 分钟前'
  if(d < 86400e3) return Math.floor(d / 3600e3) + ' 小时前'
  return Math.floor(d / 86400e3) + ' 天前'
}

/** 绝对日期：创建时间用 */
function fmtDate(ts){
  if(!ts) return '—'
  const d = new Date(ts)
  const p = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

/** 节点近似尺寸（持久化数据带渲染后的 dimensions，未渲染过用回退值） */
const sizeOf = n => [
  n.dimensions?.width || 236,
  n.dimensions?.height || (n.type === 'ifelse' ? 128 : 90)
]

/** 把流程画成 SVG 缩略图：白色节点卡 + 类型色圆点，连线为水平贝塞尔 */
function preview(flow){
  const ns = flow.nodes
  if(!ns.length) return null
  const boxes = ns.map(n => {
    const [w, h] = sizeOf(n)
    return { n, x: n.position?.x || 0, y: n.position?.y || 0, w, h }
  })
  const PAD = 30
  const minX = Math.min(...boxes.map(b => b.x)) - PAD
  const minY = Math.min(...boxes.map(b => b.y)) - PAD
  const maxX = Math.max(...boxes.map(b => b.x + b.w)) + PAD
  const maxY = Math.max(...boxes.map(b => b.y + b.h)) + PAD
  const W = Math.max(maxX - minX, 120)
  const H = Math.max(maxY - minY, 90)

  const byId = Object.fromEntries(boxes.map(b => [b.n.id, b]))
  const lines = []
  for(const e of flow.edges || []){
    const s = byId[e.source], t = byId[e.target]
    if(!s || !t) continue
    const x1 = s.x + s.w - minX, y1 = s.y + s.h / 2 - minY
    const x2 = t.x - minX, y2 = t.y + t.h / 2 - minY
    const dx = Math.max(40, Math.abs(x2 - x1) / 2)
    lines.push(`M${x1},${y1} C${x1 + dx},${y1} ${x2 - dx},${y2} ${x2},${y2}`)
  }

  const rects = boxes.map(b => {
    const meta = NODE_TYPES[b.n.type]
    const c = meta?.color || '#9AA1AD'
    return {
      x: b.x - minX, y: b.y - minY, w: b.w, h: b.h, c,
      label: (b.n.data?.name || meta?.label || '?').slice(0, 6)
    }
  })
  return { viewBox: `0 0 ${W} ${H}`, lines, rects }
}
