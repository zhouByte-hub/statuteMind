import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatCard from '@/components/monitor/StatCard/index.vue'
import LineChart from '@/components/monitor/LineChart/index.vue'
import DonutChart from '@/components/monitor/DonutChart/index.vue'
import CalendarPanel from '@/components/monitor/CalendarPanel/index.vue'
import { monitor } from '@/monitor/metrics'
import ImportTasksDrawer from '@/components/ImportTasksDrawer/index.vue'
import headerImg from '@/assets/analysis_header.png'

const WINDOW = 60 // 图表展示最近 60s 窗口
let timer = null

/* 导入任务台账抽屉显隐（最近任务 → 更多） */
const showTasks = ref(false)

/** 展示快照：仅按刷新节奏从采集层拷贝 */
const view = reactive({
  active: [], tasks: [], totals: { requests: 0, success: 0, failed: 0, skipped: 0, nodes: 0 },
  llm: { calls: 0, ttft: [], speed: [], outLen: [] },
  lastError: null,
  series: { latency: [], throughput: [], errorRate: [] }
})

const slice = k => monitor.series[k].slice(-WINDOW)

function load(){
  view.active = [...monitor.active]
  view.tasks = monitor.tasks.slice(0, 8)
  view.totals = { ...monitor.totals }
  view.llm = { calls: monitor.llm.calls, ttft: [...monitor.llm.ttft], speed: [...monitor.llm.speed], outLen: [...monitor.llm.outLen] }
  view.lastError = monitor.lastError ? { ...monitor.lastError } : null
  for(const k of Object.keys(view.series)) view.series[k] = slice(k)
}

onMounted(() => {
  load()
  timer = setInterval(load, 5000)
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

const taskStatus = computed(() => [
  { label: '成功', value: view.totals.success, color: '#2E9E5B' },
  { label: '失败', value: view.totals.failed, color: '#C63A30' },
  { label: '跳过/中止', value: view.totals.skipped, color: '#B25E00' }
])
const runningNow = computed(() => view.active.length)
const TYPE_LABEL = { search: '法条检索', judge: '行为判断', import: '知识导入', chat: '小法对话', workflow: '工作流' }
const fmtTime = ts => new Date(ts).toLocaleTimeString('zh-CN', { hour12: false })
