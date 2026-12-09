/**
 * 工作流编排视图：类 Dify 画布（Vue Flow）。
 * 左节点库 / 中画布 / 右配置抽屉 / 底运行追踪；localStorage 自动保存，可一键回到内置示例。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { MarkerType, useVueFlow, VueFlow } from '@vue-flow/core'
import { Background } from '@vue-flow/background'
import { Controls } from '@vue-flow/controls'
import '@vue-flow/core/dist/style.css'
import '@vue-flow/core/dist/theme-default.css'
import '@vue-flow/controls/dist/style.css'

import WfNode from '@/components/workflow/WfNode/index.vue'
import WfEdge from '@/components/workflow/WfEdge/index.vue'
import WfNodePanel from '@/components/workflow/WfNodePanel/index.vue'
import WfConfigDrawer from '@/components/workflow/WfConfigDrawer/index.vue'
import WfRunPanel from '@/components/workflow/WfRunPanel/index.vue'
import { NODE_TYPES, createNode } from '@/workflow/registry'
import { runFlow } from '@/workflow/executor'
import { loadStore, saveFlow, setActive, touchRun } from '@/workflow/storage'
import { beginTask, countNode, recordLlm } from '@/monitor/metrics'

const allTypes = Object.keys(NODE_TYPES)

// ---------- 多流程管理（路由 /workflow/:id 定位流程；支持新建/切换/删除） ----------
const route = useRoute()
const router = useRouter()
const store = loadStore()
// 无效 id 深链 → 回工作流首页
if(route.params.id && !store.flows.some(f => f.id === route.params.id)){
  router.replace({ name: 'workflow' })
}else if(route.params.id){
  setActive(route.params.id)
}
const current = computed(() => store.flows.find(f => f.id === store.activeId) || store.flows[0])

const flowName = ref(current.value.name)
const nodes = ref(current.value.nodes)
const edges = ref(current.value.edges.map(e => ({
  data: {}, markerEnd: MarkerType.ArrowClosed, type: 'wf', ...e
})))

/** 返回工作流首页（卡片网格） */
function backHome(){ router.push({ name: 'workflow' }) }

const canvasWrap = ref(null)
const { fitView, screenToFlowCoordinate } = useVueFlow()

// ---------- 自动保存（写入当前流程） ----------
const savedTick = ref(false)
let saveTimer = 0
watch([nodes, edges, flowName], () => {
  clearTimeout(saveTimer)
  saveTimer = setTimeout(() => {
    saveFlow(current.value.id, { name: flowName.value, nodes: nodes.value, edges: edges.value })
    savedTick.value = true
    setTimeout(() => { savedTick.value = false }, 1400)
  }, 600)
}, { deep: true })

// ---------- 画布交互 ----------
const selectedId = ref(null)
const selected = computed(() => nodes.value.find(n => n.id === selectedId.value) || null)
const selectedEdgeId = ref(null)

/** 由入边反推上游节点的输出变量（配置抽屉里的「上游变量」chips） */
const upstreamVars = computed(() => {
  if(!selected.value) return []
  const res = []
  for(const e of edges.value){
    if(e.target !== selected.value.id) continue
    const src = nodes.value.find(n => n.id === e.source)
    if(!src) continue
    const meta = NODE_TYPES[src.type]
    if(!meta) continue
    for(const v of meta.outVars){
      res.push({ nodeId: src.id, nodeLabel: src.data.name || meta.label, varName: v.name, varLabel: v.label })
    }
  }
  return res
})

function onNodeClick({ node }){ selectedId.value = node.id; selectedEdgeId.value = null }
function onEdgeClick({ edge }){ selectedEdgeId.value = edge.id; selectedId.value = null }
function onPaneClick(){ selectedId.value = null; selectedEdgeId.value = null }

/** 删除节点（连带相邻连线）；运行中禁止，防止打断执行器 */
function removeNode(id){
  if(running.value) return
  nodes.value = nodes.value.filter(n => n.id !== id)
  edges.value = edges.value.filter(e => e.source !== id && e.target !== id)
  if(selectedId.value === id) selectedId.value = null
}

function removeEdge(id){
  if(running.value) return
  edges.value = edges.value.filter(e => e.id !== id)
  if(selectedEdgeId.value === id) selectedEdgeId.value = null
}

/** Backspace / Delete 删除选中的节点或连线（输入框内按键不拦截） */
function onCanvasKey(e){
  const t = e.target
  if(t && (t.isContentEditable || /^(INPUT|TEXTAREA|SELECT)$/.test(t.tagName || ''))) return
  if(e.key !== 'Backspace' && e.key !== 'Delete') return
  if(selectedId.value){ e.preventDefault(); removeNode(selectedId.value) }
  else if(selectedEdgeId.value){ e.preventDefault(); removeEdge(selectedEdgeId.value) }
}

onMounted(() => {
  window.addEventListener('keydown', onCanvasKey)
  nextTick(() => fitView({ padding: 0.18, maxZoom: 1.1 }))
})
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onCanvasKey)
})

function onConnect(conn){
  if(!conn.source || !conn.target || conn.source === conn.target) return
  const dup = edges.value.some(e =>
    e.source === conn.source && e.target === conn.target
    && (e.sourceHandle ?? null) === (conn.sourceHandle ?? null)
  )
  if(dup) return
  edges.value.push({
    id: `e_${Date.now().toString(36)}${Math.random().toString(36).slice(2, 5)}`,
    source: conn.source, target: conn.target,
    sourceHandle: conn.sourceHandle ?? undefined,
    targetHandle: conn.targetHandle ?? undefined,
    type: 'wf', markerEnd: MarkerType.ArrowClosed, data: {}
  })
}

function onDrop(e){
  const type = e.dataTransfer?.getData('application/wf-type')
  if(!type || !NODE_TYPES[type]) return
  const position = screenToFlowCoordinate({ x: e.clientX, y: e.clientY })
  addNodeAt(type, position)
}

function onAddFromPanel(type){
  const r = canvasWrap.value?.getBoundingClientRect()
  const jitter = () => (Math.random() - 0.5) * 60
  const position = screenToFlowCoordinate({
    x: (r?.left || 0) + (r?.width || 800) / 2 + jitter(),
    y: (r?.top || 0) + (r?.height || 500) / 2 + jitter()
  })
  addNodeAt(type, position)
  selectedId.value = null
}

function addNodeAt(type, position){
  const n = createNode(type, position)
  if(n) nodes.value.push(n)
}

function clearCanvas(){
  nodes.value = []
  edges.value = []
  selectedId.value = null
}

// ---------- 运行 ----------
const showRun = ref(false)
const running = ref(false)
const runLogs = ref([])
const runAnswer = ref('')
const runMs = ref(0)
const runErr = ref('')
const runInput = reactive({})
let abortCtl = null

const startNode = computed(() => nodes.value.find(n => n.type === 'start'))
const inputFields = computed(() => startNode.value?.data.fields || [])

function openRun(){
  for(const f of inputFields.value){
    if(!(f.name in runInput)) runInput[f.name] = ''
  }
  runErr.value = ''
  showRun.value = true
}

async function doRun(){
  if(!startNode.value){
    runErr.value = '画布缺少「开始」节点，请从左侧节点库添加后再运行。'
    return
  }
  abortCtl?.abort()
  abortCtl = new AbortController()
  for(const n of nodes.value){ n.data.status = 'idle'; n.data.result = '' }
  for(const e of edges.value){ e.data = { ...(e.data || {}), active: false, done: false } }
  runLogs.value = []
  runAnswer.value = ''
  runMs.value = 0
  runErr.value = ''
  running.value = true
  showRun.value = true
  const endTask = beginTask('workflow', flowName.value || '未命名流程')
  touchRun(store.activeId)

  const finished = runFlow(
    { name: flowName.value, nodes: nodes.value, edges: edges.value, input: { ...runInput } },
    {
      onEdgeState: (id, s) => {
        const e = edges.value.find(x => x.id === id)
        if(e) e.data = { ...(e.data || {}), active: s === 'active', done: s === 'done' }
      },
      onNodeFinish: (id, status) => { countNode(status === 'success') },
      onLlmMetric: recordLlm,
      onToken: t => { runAnswer.value += t }
    },
    abortCtl.signal
  )
  try{
    const r = await finished
    runLogs.value = r.logs
    runMs.value = r.ms
    if(r.answer) runAnswer.value = r.answer
    endTask('success', `${r.logs.length} 个节点 · ${r.ms}ms`)
  }catch(err){
    if(err?.name !== 'AbortError'){
      runErr.value = err?.message || '运行出错'
      endTask('failed', err?.message || '运行出错')
    }else{
      endTask('skipped', '已手动停止')
    }
  }finally{
    running.value = false
  }
}

function stopRun(){ abortCtl?.abort() }
