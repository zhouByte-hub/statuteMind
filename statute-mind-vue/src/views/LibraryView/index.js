import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ChipsRow from '@/components/ChipsRow/index.vue'
import LibRow from '@/components/LibRow/index.vue'
import ImportProgress from '@/components/ImportProgress/index.vue'
import ImportTasksDrawer from '@/components/ImportTasksDrawer/index.vue'
import { store } from '@/store/app'
import { useNav } from '@/composables/useNav'
import { CATS, STATUTES, statuteDetail } from '@/data/mock'
import { supportExtensions, uploadDocument, uploadProgress } from '@/api/import'
import { beginTask } from '@/monitor/metrics'

const route = useRoute()
const router = useRouter()
const { openSearch, openStatute } = useNav()

const over = ref(false)
const uploading = ref(false)
const fileEl = ref(null)
const flashSeqs = reactive({}) // 条目 id → 定位高亮触发序号

/* 导入任务状态：驱动右上角气泡（ImportProgress 组件） */
const job = reactive({
  active: false,      // 气泡可见
  phase: 'idle',      // upload | merge | task | done | error | idle
  pct: 0,             // 本地估算上传进度 0-100
  txt: '',
  name: '',
  size: 0,
  taskId: '',         // 导入任务 ID（气泡「查看解析日志」入口用）
  uploadId: '',       // 分片上传任务 ID（/import/progress 轮询用）
  srvDone: 0,         // 服务端确认已落盘分片数（/import/progress）
  srvTotal: 0,        // 服务端确认总分片数
  srvPct: 0           // 服务端确认进度百分比
})

/** 服务端分片进度轮询：每 2s 查询 /import/progress，进入合并阶段后停止（分片目录已清理） */
let progressTimer = null
function stopProgressPoll(){ clearInterval(progressTimer); progressTimer = null }
function pollUploadProgress(uploadId){
  stopProgressPoll()
  progressTimer = setInterval(async () => {
    try{
      const p = await uploadProgress(uploadId)
      job.srvDone = (p.uploadedChunks || []).length
      job.srvTotal = p.totalChunk || 0
      job.srvPct = p.progress || 0
    }catch{ /* 接口暂不可用时回退展示本地估算进度 */ }
  }, 2000)
}

/* 知识库内容搜索（本地过滤：法规名 / 条号 / 主题 / 关键词 / 正文） */
const q = ref('')

/* 上传拟态框：弹层显隐 + 表单状态（文件 / 分类 / 描述） */
const showUp = ref(false)
const mOver = ref(false)
const upType = ref('导入')
const upDesc = ref('')
const picked = ref(null)
const typeItems = ['导入', ...CATS.slice(1)]
const typeOpen = ref(false)
const typeWrap = ref(null)
/* 支持的扩展名：先给默认值，挂载后从 /import/supportFile 拉取覆盖 */
const allowedExt = ['md', 'markdown', 'docx', 'xlsx', 'xlsm', 'pdf']
const extErr = ref('')
supportExtensions().then(list => { allowedExt.splice(0, allowedExt.length, ...list) })
/** 选中文件并校验扩展名（弹层选择 / 拖入共用） */
function setPicked(f){
  picked.value = f || null
  extErr.value = ''
  if(!f) return
  const ext = f.name.split('.').pop().toLowerCase()
  if(!allowedExt.includes(ext)) extErr.value = `暂不支持 .${ext} 格式，请选择 ${allowedExt.map(e => '.' + e).join(' / ')}`
}
/** 选中类型并收起选项列表 */
function pickType(t){
  upType.value = t
  typeOpen.value = false
}
/** 点击下拉框外部时收起选项列表 */
function onDocClick(e){
  if(typeOpen.value && !typeWrap.value?.contains(e.target)) typeOpen.value = false
}
window.addEventListener('click', onDocClick)

function openModal(){
  if(uploading.value) return
  showUp.value = true
}
function closeModal(){
  showUp.value = false
  mOver.value = false
  typeOpen.value = false
  picked.value = null
  extErr.value = ''
  upType.value = '导入'
  upDesc.value = ''
}
/** 弹层内点击/拖入选中的文件（选择真实文件名） */
function onModalDrop(e){
  mOver.value = false
  setPicked(e.dataTransfer?.files?.[0])
}
function onModalPick(e){
  setPicked(e.target.files?.[0])
  e.target.value = '' // 允许重复选择同一文件
}
/** 确认上传：校验通过后关闭弹层，进入真实分片上传流程 */
function confirmUpload(){
  if(uploading.value || !picked.value || extErr.value) return
  const file = picked.value
  closeModal()
  runUpload(file)
}

const all = computed(() => [...store.uploaded, ...STATUTES])
const counts = computed(() => {
  const c = {}
  all.value.forEach(s => { c[s.cat] = (c[s.cat] || 0) + 1 })
  return c
})
const catItems = computed(() => CATS
  .filter(c => c === '全部' || counts.value[c])
  .map(c => ({
    value: c, label: c,
    count: c === '全部' ? all.value.length : counts.value[c],
    active: store.catFilter === c
  })))
const filtered = computed(() => {
  const kw = q.value.trim().toLowerCase()
  return all.value.filter(s => (store.catFilter === '全部' || s.cat === store.catFilter)
    && (!kw || [s.law, s.art, s.subj, s.cat, ...(s.kws || []), s.text].join('\n').toLowerCase().includes(kw)))
})

/** 右栏分类分布：内置分类按 CATS 序排列，导入类垫后 */
const distItems = computed(() => [
  ...CATS.slice(1).filter(c => counts.value[c]).map(c => ({ name: c, n: counts.value[c] })),
  ...(counts.value['导入'] ? [{ name: '导入', n: counts.value['导入'] }] : [])
])

/** 时间轴：每部法律按其在库中的首条条文取现行版本时间，倒序（避免同法多条挤占年份） */
const tlItems = computed(() => {
  const seen = new Set()
  const items = []
  for (const s of STATUTES) {
    if (seen.has(s.law)) continue
    seen.add(s.law)
    items.push({ ...s, date: statuteDetail(s.id)?.meta.versions[0]?.date || '' })
  }
  return items.sort((a, b) => b.date.localeCompare(a.date))
})

/** 时间轴按年份分组（tlItems 已倒序） */
const tlGroups = computed(() => {
  const map = new Map()
  for (const s of tlItems.value) {
    const y = s.date.slice(0, 4)
    if (!map.has(y)) map.set(y, [])
    map.get(y).push(s)
  }
  return [...map.entries()].map(([year, items]) => ({ year, items }))
})
const rows = computed(() => {
  const order = store.catFilter === '全部' ? ['导入', ...CATS.slice(1)].filter(g => filtered.value.some(s => s.cat === g)) : [store.catFilter]
  let i = 0
  return order.map(g => ({ name: g, items: filtered.value.filter(s => s.cat === g).map(s => ({ s, i: i++ })) }))
})

function flashRow(id){
  flashSeqs[id] = (flashSeqs[id] || 0) + 1
}

/** 真实分片上传：指纹 → init → 逐片上传（断点续传）→ merge → task:start；进度展示于右上角气泡与进度抽屉 */
async function runUpload(file){
  if(uploading.value) return
  const end = beginTask('import', file.name)
  uploading.value = true
  stopProgressPoll()
  Object.assign(job, {
    active: true, phase: 'upload', pct: 0, txt: '准备上传…',
    name: file.name, size: file.size, taskId: '',
    uploadId: '', srvDone: 0, srvTotal: 0, srvPct: 0
  })
  try{
    const r = await uploadDocument(file, {
      onHash: p => { job.phase = 'upload'; job.pct = Math.round(p * 8); job.txt = `计算文件指纹 ${Math.round(p * 100)}%` },
      onInit: init => { job.uploadId = init.uploadId; pollUploadProgress(init.uploadId) },
      onChunk: (done, total) => { job.phase = 'upload'; job.pct = 8 + Math.round((done / total) * 82); job.txt = `分片上传 ${done}/${total} · ${(file.size / 1048576).toFixed(1)}MB` },
      onStage: s => {
        if(s.includes('合并')){ job.phase = 'merge'; stopProgressPoll() }
        else if(s.includes('创建')) job.phase = 'task'
        job.pct = Math.max(job.pct, 90)
        job.txt = s
      }
    })
    job.pct = 100
    job.taskId = r.taskId
    job.phase = 'done'
    job.txt = `导入成功，解析任务已创建（${String(r.taskId).slice(0, 8)}…），解析入库为异步流程，解析日志可在监控页任务台账查看`
    if(store.catFilter !== '全部' && store.catFilter !== '导入') store.setFilter('全部')
    store.uploaded.forEach(u => flashRow(u.id))
    end('success', '导入任务已创建')
  }catch(e){
    stopProgressPoll()
    job.phase = 'error'
    job.txt = `上传失败：${e.message || e}`
    end('failed', String(e.message || e))
  }finally{
    uploading.value = false
  }
}
/** 气泡上的关闭按钮：隐藏气泡 */
function dismissJob(){ job.active = false }
/** 气泡「查看解析日志」：打开任务台账抽屉并定位当前任务 */
const showLedger = ref(false)
onBeforeUnmount(() => {
  stopProgressPoll()
  window.removeEventListener('keydown', onKey)
  window.removeEventListener('click', onDocClick)
})
/** ESC 关闭上传弹层（含下拉选项列表） */
function onKey(e){
  if(e.key !== 'Escape' || !showUp.value) return
  if(typeOpen.value){ typeOpen.value = false; return }
  closeModal()
}
window.addEventListener('keydown', onKey)

function onDrop(e){
  over.value = false
  setPicked(e.dataTransfer?.files?.[0]) // 拖入的文件预填入弹层
  openModal() // 拖入文件同样先弹窗，由用户确认分类与描述后再上传
}

/** 弹层上传区点击：打开系统文件选择框 */
function pickFile(){ fileEl.value?.click() }

/** 「在知识库查看」深链：定位 + 蓝底高亮；随后清参便于同条目重复触发 */
watch(() => route.query.lib, async id => {
  if(!id) return
  await Promise.resolve()
  flashRow(id)
  router.replace({ name: 'library' })
}, { immediate: true })

watch(() => store.replay, r => { if(r?.type === 'library') flashRow(r.id) })
