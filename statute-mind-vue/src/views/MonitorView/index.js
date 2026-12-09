import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatCard from '@/components/monitor/StatCard/index.vue'
import LineChart from '@/components/monitor/LineChart/index.vue'
import DonutChart from '@/components/monitor/DonutChart/index.vue'
import CalendarPanel from '@/components/monitor/CalendarPanel/index.vue'
import { monitor } from '@/monitor/metrics'
import ImportTasksDrawer from '@/components/ImportTasksDrawer/index.vue'

const WINDOW = 60    // 图表展示最近 60s 窗口
const REFRESH = 5000 // 快照刷新节奏
let timer = null

/* 导入任务台账抽屉显隐（最近任务 → 导入台账） */
const showTasks = ref(false)
/* 最近一次快照时刻 */
const updatedAt = ref(0)

/** 展示快照：仅按刷新节奏从采集层拷贝 */
const view = reactive({
  active: [], tasks: [], recent: [],
  totals: { requests: 0, success: 0, failed: 0, skipped: 0, nodes: 0 },
  llm: { calls: 0, ttft: [], speed: [], outLen: [] },
  lastError: null,
  series: { latency: [], throughput: [], errorRate: [] }
})

const slice = k => monitor.series[k].slice(-WINDOW)

function load(){
  view.active = [...monitor.active]
  view.tasks = monitor.tasks.slice(0, 8)
  view.recent = monitor.tasks.slice(0, 30)
  view.totals = { ...monitor.totals }
  view.llm = { calls: monitor.llm.calls, ttft: [...monitor.llm.ttft], speed: [...monitor.llm.speed], outLen: [...monitor.llm.outLen] }
  view.lastError = monitor.lastError ? { ...monitor.lastError } : null
  for(const k of Object.keys(view.series)) view.series[k] = slice(k)
  updatedAt.value = Date.now()
}

onMounted(() => {
  load()
  timer = setInterval(load, REFRESH)
})
onBeforeUnmount(() => clearInterval(timer))

/* ===== 阈值与告警 ===== */
const TH = { latencyMax: 2000, errRateMax: 10, ttftMax: 3000 }

const latencyNow = computed(() => lastVal(view.series.latency))
const errRateNow = computed(() => lastVal(view.series.errorRate))
function lastVal(arr){ for(let i = arr.length - 1; i >= 0; i--) if(arr[i] != null) return arr[i]; return null }

/** 大模型推理聚合值（数组序：新在前） */
const llmAgg = computed(() => {
  const L = view.llm
  const avg = a => a.length ? Math.round(a.reduce((s, v) => s + v, 0) / a.length) : null
  return { calls: L.calls, ttft: avg(L.ttft), speed: avg(L.speed), outLen: avg(L.outLen), last: L.ttft[0] ?? null }
})
const llmTtftOk = computed(() => llmAgg.value.last == null || llmAgg.value.last <= TH.ttftMax)

const alerts = computed(() => {
  const list = []
  if(latencyNow.value != null && latencyNow.value > TH.latencyMax) list.push(`平均响应延迟 ${latencyNow.value}ms 超过 ${TH.latencyMax}ms 阈值`)
  if(errRateNow.value != null && errRateNow.value > TH.errRateMax) list.push(`错误率 ${errRateNow.value}% 超过 ${TH.errRateMax}% 阈值`)
  if(!llmTtftOk.value) list.push(`LLM 首 Token 延迟 ${llmAgg.value.last}ms 超过 ${TH.ttftMax}ms 阈值`)
  if(view.lastError && Date.now() - view.lastError.at < 8000) list.push(`发生未捕获异常：${view.lastError.msg}`)
  return list
})

/* ===== 任务执行 ===== */
const runningNow = computed(() => view.active.length)
const done = computed(() => view.totals.success + view.totals.failed + view.totals.skipped)
const successRate = computed(() => done.value ? Math.round(view.totals.success / done.value * 1000) / 10 : null)
const avgMs = computed(() => view.recent.length ? Math.round(view.recent.reduce((s, t) => s + t.ms, 0) / view.recent.length) : null)
/** 耗时条：以最近任务中的最大耗时为满格 */
const maxMs = computed(() => Math.max(1, ...view.recent.map(t => t.ms)))
const msPct = ms => Math.max(4, Math.round(ms / maxMs.value * 100))

const taskStatus = computed(() => [
  { label: '成功', value: view.totals.success, color: '#1F9D62' },
  { label: '失败', value: view.totals.failed, color: '#D43D33' },
  { label: '跳过/中止', value: view.totals.skipped, color: '#C77700' }
])

/* 任务类型：与站点五个模式一一对应 */
const TYPE_META = {
  search: { label: '法条检索', color: '#3D5CE5' },
  judge: { label: '行为判断', color: '#7A5AF8' },
  import: { label: '知识导入', color: '#1F9D62' },
  chat: { label: '小法对话', color: '#C77700' },
  workflow: { label: '工作流', color: '#0E9AA7' }
}
const TYPE_LABEL = Object.fromEntries(Object.entries(TYPE_META).map(([k, v]) => [k, v.label]))
const TYPE_COLOR = type => TYPE_META[type]?.color || '#98A1B3'

/* 任务耗时分布：按响应阈值分四档（最近任务） */
const latencyDist = computed(() => [
  { label: '≤ 500ms', color: '#1F9D62', value: view.recent.filter(t => t.ms <= 500).length },
  { label: '0.5 – 1s', color: '#3D5CE5', value: view.recent.filter(t => t.ms > 500 && t.ms <= 1000).length },
  { label: '1 – 2s', color: '#C77700', value: view.recent.filter(t => t.ms > 1000 && t.ms <= TH.latencyMax).length },
  { label: '> 2s', color: '#D43D33', value: view.recent.filter(t => t.ms > TH.latencyMax).length }
])
const latencyMax = computed(() => Math.max(1, ...latencyDist.value.map(d => d.value)))

/* ===== 检索与入库（按日聚合记录，取今日） ===== */
const pad = n => String(n).padStart(2, '0')
const dayKey = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
const today = computed(() => monitor.days[dayKey(new Date())] || null)

const rag = computed(() => {
  const d = today.value
  const n = d?.rag || 0
  const hit = d?.ragHit || 0
  return {
    n, hit,
    rate: n ? Math.round(hit / n * 100) : null,
    avgHits: hit ? Math.round((d.ragScore || 0) / hit * 10) / 10 : null
  }
})
const imp = computed(() => {
  const d = today.value
  const n = d?.imp || 0
  const ok = d?.impOk || 0
  return { n, ok, rate: n ? Math.round(ok / n * 100) : null }
})

/** 近 7 日运行量（任务数 / 法条检索次数） */
const week = computed(() => {
  const base = new Date(); base.setHours(0, 0, 0, 0)
  const out = []
  for(let i = 6; i >= 0; i--){
    const d = new Date(base.getTime() - i * 86400000)
    const r = monitor.days[dayKey(d)]
    out.push({ key: dayKey(d), label: i ? `${d.getMonth() + 1}/${d.getDate()}` : '今日', t: r?.t || 0, rag: r?.rag || 0 })
  }
  return out
})
const weekMax = computed(() => Math.max(1, ...week.value.map(d => Math.max(d.t, d.rag))))

/* ===== 顶栏核心指标 ===== */
const headKpis = computed(() => {
  const t = view.totals, r = rag.value
  return [
    { label: '任务成功率', value: successRate.value ?? '—', unit: successRate.value == null ? '' : '%',
      sub: done.value ? `成功 ${t.success} · 失败 ${t.failed} · 跳过 ${t.skipped}` : '尚无已完成任务' },
    { label: '累计任务', value: t.requests, unit: '次',
      sub: `工作流节点 ${t.nodes} 个 · 运行中 ${view.active.length}` },
    { label: '平均任务耗时', value: avgMs.value ?? '—', unit: 'ms',
      sub: view.recent.length ? `最近 ${view.recent.length} 条任务均值` : '暂无任务记录' },
    { label: '今日检索命中率', value: r.rate ?? '—', unit: r.rate == null ? '' : '%',
      sub: r.n ? `法条检索 ${r.n} 次 · 平均命中 ${r.avgHits ?? '—'} 条` : '今日暂无检索' }
  ]
})

const fmtTime = ts => new Date(ts).toLocaleTimeString('zh-CN', { hour12: false })
