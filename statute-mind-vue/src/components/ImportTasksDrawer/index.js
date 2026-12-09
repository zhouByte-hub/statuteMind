
import { computed, h, onBeforeUnmount, ref, watch } from 'vue'
import {
  NDrawer, NDrawerContent, NDataTable, NTag, NTooltip, NPagination,
  NButton, NEmpty, NSpin
} from 'naive-ui'
import { importTaskList } from '@/api/import'
const props = defineProps({
  open: { type: Boolean, default: false },
  /** 打开时自动定位并弹出该任务的导入日志（气泡「查看解析日志」入口用） */
  focusTaskId: { type: String, default: '' }
})
const emit = defineEmits(['close'])

const tasks = ref([])
const loading = ref(false)
const errMsg = ref('')
const logTask = ref(null) // 当前查看日志的任务（右侧抽屉）
const page = ref(1)       // 服务端分页：页码从 1 起
const size = 10           // 每页条数（后端最小 10）
const total = ref(0)      // 总任务数

const running = computed(() => tasks.value.some(t => ['UN_INVOKE', 'INVOKE', 'RE_INVOKE'].includes(t.taskStatus)))

/* 状态值 → NTag 颜色（展示仍为 taskStatus 原始值） */
const STATUS_TYPE = {
  UN_INVOKE: 'default',
  INVOKE: 'info',
  RE_INVOKE: 'info',
  END: 'success',
  ERROR: 'error'
}

/** 执行时间：updateTime - createTIme；小于一分钟以秒为单位，超过一分钟以分钟为单位 */
function durationOf(row){
  if(!row.createTIme || !row.updateTime) return '—'
  const s = (new Date(row.updateTime) - new Date(row.createTIme)) / 1000
  if(isNaN(s) || s < 0) return '—'
  return s < 60 ? `${Math.max(1, Math.round(s))} 秒` : `${Math.round(s / 60)} 分钟`
}

/** 失败明细：msg 为 filename → 错误信息的 JSON，解析失败降级为原始文本 */
function failedMap(t){
  if(!t.msg || t.msg === '{}') return {}
  try{ return JSON.parse(t.msg) }catch{ return { __raw: t.msg } }
}

/** 单个文件的解析结果日志 */
function fileLog(t, name){
  const fm = failedMap(t)
  if(fm[name]) return { type: 'error', label: '失败', detail: fm[name] }
  if(fm.__raw) return { type: 'error', label: '失败', detail: fm.__raw }
  if(t.taskStatus === 'END') return { type: 'success', label: '成功', detail: '解析 → 分片 → 向量化 → 持久化 全部完成，已进入检索链路' }
  if(['INVOKE', 'RE_INVOKE'].includes(t.taskStatus)) return { type: 'info', label: '解析中', detail: '后端解析进行中（解析文档 → 内容分片 → 向量化 → 持久化）' }
  return { type: 'default', label: '排队中', detail: '等待后端调度执行' }
}

const fmtTime = s => {
  if(!s) return '—'
  const d = new Date(s)
  return isNaN(d) ? s : d.toLocaleString('zh-CN', { hour12: false })
}

/** 归一化后端原始实体：从 uploadFilesJson 解析文件名列表 */
function normalize(e){
  let filenames = []
  try{
    filenames = (JSON.parse(e.uploadFilesJson || '[]') || [])
      .map(f => f?.filename).filter(Boolean)
  }catch{ /* JSON 解析失败降级为空列表 */ }
  return { ...e, filenames }
}

/** 表格列定义 */
const columns = [
  { align: 'center', title: '任务ID', key: 'taskId', width: 180, render: row =>
      h('span', { title: row.taskId, style: 'cursor:help;font-variant-numeric:tabular-nums' }, String(row.taskId).slice(0, 25) + '…') },
  { align: 'center', title: '客户端IP', key: 'submitIp', width: 130, ellipsis: { tooltip: true }, render: row => row.submitIp || '—' },
  { align: 'center', title: '状态', key: 'taskStatus', width: 110, render: row =>
      h(NTag, { type: STATUS_TYPE[row.taskStatus] || 'default', size: 'small', bordered: false, round: true },
        { default: () => row.taskStatus || '—' }) },
  { align: 'center', title: '创建时间', key: 'createTIme', width: 165, render: row => fmtTime(row.createTIme) },
  { align: 'center', title: '更新时间', key: 'updateTime', width: 165, render: row => fmtTime(row.updateTime) },
  { align: 'center', title: '执行时间', key: 'duration', width: 95, render: row => durationOf(row) },
  { align: 'center', title: '失败情况', key: 'failed', width: 100, render: row => row.failedCount > 0
      ? h(NTooltip, { style: 'white-space:pre-line;max-width:320px' }, {
          trigger: () => h(NTag, { type: 'error', size: 'small', bordered: false, round: true }, { default: () => '失败' }),
          default: () => `失败文件数：${row.failedCount}\n失败原因：${row.msg || '未记录'}`
        })
      : h(NTag, { type: 'success', size: 'small', bordered: false, round: true }, { default: () => '成功' }) },
  { align: 'center', title: '操作', key: 'op', width: 130, render: row =>
      h(NButton, { size: 'small', type: 'primary', quaternary: true, onClick: () => { logTask.value = row } },
        { default: () => '查看执行日志' }) }
]

async function load(){
  loading.value = true
  errMsg.value = ''
  try{
    const resp = await importTaskList({ page: page.value, size })
    total.value = resp?.total || 0
    tasks.value = (resp?.records || []).map(normalize)
    // 页码越界矫正（如当前页数据被删光）
    const maxPage = Math.max(1, Math.ceil(total.value / size))
    if(!tasks.value.length && total.value > 0 && page.value > maxPage){
      page.value = maxPage
      loading.value = false
      return load()
    }
    // 日志抽屉打开时同步刷新其任务数据
    if(logTask.value){
      logTask.value = tasks.value.find(t => t.taskId === logTask.value.taskId) || logTask.value
    }
  }catch(e){
    errMsg.value = `台账加载失败：${e.message || e}`
  }finally{
    loading.value = false
  }
}
function onPageChange(p){ page.value = p; load() }

/* 打开时拉取一次（focusTaskId 命中则直接弹出其日志）；进行中每 5s 轮询 */
let timer = null
watch(() => props.open, async o => {
  clearInterval(timer)
  timer = null
  if(o){
    await load()
    if(props.focusTaskId) logTask.value = tasks.value.find(t => t.taskId === props.focusTaskId) || null
    timer = setInterval(() => { if(running.value) load() }, 5000)
  }else{
    logTask.value = null
  }
})
onBeforeUnmount(() => clearInterval(timer))
