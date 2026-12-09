/**
 * 导入进度气泡：右上角悬浮展示导入进度
 * - 阶段文案（指纹计算 / 分片上传 / 合并 / 创建任务）由 LibraryView 驱动
 * - 服务端分片进度从 /import/progress 轮询获取（job.srv* 字段），上传期间叠加展示
 * - 成功后绿色打勾自动消失，失败红色保留
 */
import { computed, onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps({
  /** 导入任务状态对象（由 LibraryView 驱动）：{ active, phase: upload|merge|task|done|error, pct, txt, name, size, srvDone, srvTotal, srvPct } */
  job: { type: Object, required: true }
})
const emit = defineEmits(['dismiss', 'viewLog'])

let dismissTimer = null
const hovered = ref(false)
const RUNNING = ['upload', 'merge', 'task']
const running = computed(() => RUNNING.includes(props.job.phase))

/* 成功后自动消失；悬浮时暂停倒计时，移出后再短暂延时消失 */
watch(() => props.job.phase, p => {
  clearTimeout(dismissTimer)
  if(p === 'done' && !hovered.value) dismissTimer = setTimeout(() => emit('dismiss'), 8000)
})
function onEnter(){
  hovered.value = true
  clearTimeout(dismissTimer)
}
function onLeave(){
  hovered.value = false
  if(props.job.phase === 'done') dismissTimer = setTimeout(() => emit('dismiss'), 1500)
}
onBeforeUnmount(() => clearTimeout(dismissTimer))

const tone = computed(() => props.job.phase === 'done' ? 'ok' : props.job.phase === 'error' ? 'err' : 'run')

/* 服务端分片进度（/import/progress）：上传阶段且有数据时展示服务端确认值，否则回退本地估算 */
const srvKnown = computed(() => props.job.phase === 'upload' && props.job.srvTotal > 0)
const barPct = computed(() => srvKnown.value ? props.job.srvPct : props.job.pct)
const progressTxt = computed(() => {
  if(srvKnown.value) return `已上传分片 ${props.job.srvDone}/${props.job.srvTotal} · 服务端确认 ${props.job.srvPct}%`
  return props.job.txt
})
const sizeTxt = computed(() => props.job.size ? ` · ${(props.job.size / 1048576).toFixed(1)}MB` : '')
