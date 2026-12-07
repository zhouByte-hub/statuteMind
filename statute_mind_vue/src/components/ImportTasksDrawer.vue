<script setup>
/**
 * 导入任务台账抽屉：
 * - 底部弹出抽屉：任务表格（状态 / 文件 / 失败数 / 时间 / 操作）
 * - 行内「查看日志」→ 右侧再弹出「导入日志」抽屉，逐文件展示解析结果与失败明细
 * 从「运行监控 → 最近任务 → 更多」触发；有进行中任务时每 5s 自动刷新
 */
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { importTaskLogs } from '@/api/import'

const props = defineProps({ open: { type: Boolean, default: false } })
const emit = defineEmits(['close'])

const tasks = ref([])
const loading = ref(false)
const errMsg = ref('')
const logTask = ref(null) // 当前查看日志的任务（右侧抽屉）

const STATUS_MAP = {
  UN_INVOKE: { label: '排队中', cls: 'wait' },
  INVOKE: { label: '解析中', cls: 'run' },
  RE_INVOKE: { label: '重新执行', cls: 'run' },
  END: { label: '已完成', cls: 'ok' },
  ERROR: { label: '已失败', cls: 'err' }
}
const running = computed(() => tasks.value.some(t => ['UN_INVOKE', 'INVOKE', 'RE_INVOKE'].includes(t.taskStatus)))

function statusOf(t){
  const s = STATUS_MAP[t.taskStatus] || { label: t.taskStatus || '未知', cls: 'wait' }
  if(s.cls === 'ok' && t.failedCount > 0) return { label: `部分失败（${t.failedCount}）`, cls: 'warn' }
  return s
}

/** 失败明细：msg 为 filename → 错误信息的 JSON，解析失败降级为原始文本 */
function failedMap(t){
  if(!t.msg || t.msg === '{}') return {}
  try{ return JSON.parse(t.msg) }catch{ return { __raw: t.msg } }
}

/** 单个文件的解析结果日志 */
function fileLog(t, name){
  const fm = failedMap(t)
  if(fm[name]) return { cls: 'err', label: '失败', detail: fm[name] }
  if(fm.__raw) return { cls: 'err', label: '失败', detail: fm.__raw }
  if(t.taskStatus === 'END') return { cls: 'ok', label: '成功', detail: '解析 → 分片 → 向量化 → 持久化 全部完成，已进入检索链路' }
  if(['INVOKE', 'RE_INVOKE'].includes(t.taskStatus)) return { cls: 'run', label: '解析中', detail: '后端解析进行中（解析文档 → 内容分片 → 向量化 → 持久化）' }
  return { cls: 'wait', label: '排队中', detail: '等待后端调度执行' }
}

const fmtTime = s => {
  if(!s) return '—'
  const d = new Date(s)
  return isNaN(d) ? s : d.toLocaleString('zh-CN', { hour12: false })
}

async function load(){
  loading.value = true
  errMsg.value = ''
  try{
    const list = await importTaskLogs(100)
    tasks.value = Array.isArray(list) ? list : []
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

/* 打开时拉取一次；进行中每 5s 轮询 */
let timer = null
watch(() => props.open, o => {
  clearInterval(timer)
  timer = null
  if(o){
    load()
    timer = setInterval(() => { if(running.value) load() }, 5000)
  }else{
    logTask.value = null
  }
})
onBeforeUnmount(() => {
  clearInterval(timer)
  window.removeEventListener('keydown', onKey)
})

/* ESC 关闭顶层弹层：先日志抽屉，再台账抽屉 */
function onKey(e){
  if(e.key !== 'Escape' || !props.open) return
  if(logTask.value) logTask.value = null
  else emit('close')
}
watch(() => props.open, o => {
  if(o) window.addEventListener('keydown', onKey)
  else window.removeEventListener('keydown', onKey)
})
</script>

<template>
  <!-- 底部弹出的台账抽屉 -->
  <div v-if="open" class="bsOverlay" @click.self="emit('close')">
    <div class="bsheet" role="dialog" aria-label="导入任务台账">
      <header class="bHead">
        <div class="bTitle">
          <h2>导入任务台账</h2>
          <p>共 <b class="num-tab">{{ tasks.length }}</b> 条任务{{ running ? ' · 有进行中任务，自动刷新中' : '' }} · 点击行尾「查看日志」查看逐文件解析结果</p>
        </div>
        <button class="refresh" :class="{ spinning: loading }" aria-label="刷新台账" @click="load">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M20 12a8 8 0 1 1-2.34-5.66M20 4v4h-4" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
          刷新
        </button>
        <button class="bClose" aria-label="关闭台账" @click="emit('close')">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
          </svg>
        </button>
      </header>

      <p v-if="errMsg" class="err" role="alert">{{ errMsg }}</p>
      <div v-if="!tasks.length && !loading && !errMsg" class="empty">
        暂无导入任务 —— 到「知识库」上传文档后，任务会记录在这里
      </div>

      <div v-else class="tWrap">
        <table class="tTable">
          <thead>
            <tr>
              <th>状态</th>
              <th>导入文件</th>
              <th class="num">失败</th>
              <th>创建时间</th>
              <th>最近变更</th>
              <th class="op">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="t in tasks" :key="t.taskId" :class="{ sel: logTask?.taskId === t.taskId }">
              <td><span class="st" :class="statusOf(t).cls">{{ statusOf(t).label }}</span></td>
              <td class="fname" :title="t.filenames.join('、')">
                {{ t.filenames.join('、') || '未知文件' }}
                <em v-if="t.filenames.length > 1" class="num-tab">{{ t.filenames.length }} 个</em>
              </td>
              <td class="num num-tab" :class="{ bad: t.failedCount > 0 }">{{ t.failedCount }}</td>
              <td class="num-tab dim">{{ fmtTime(t.createTime) }}</td>
              <td class="num-tab dim">{{ fmtTime(t.updateTime) }}</td>
              <td class="op">
                <button class="logBtn" @click="logTask = t">
                  查看日志
                  <svg width="12" height="12" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <path d="m9 6 6 6-6 6" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
                  </svg>
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>

  <!-- 右侧弹出的导入日志抽屉 -->
  <div v-if="logTask" class="lOverlay" @click.self="logTask = null">
    <aside class="lPanel" role="dialog" aria-label="导入日志">
      <header class="lHead">
        <div class="lTitle">
          <h2>导入日志</h2>
          <p :title="logTask.filenames.join('、')">{{ logTask.filenames.join('、') || '未知文件' }}</p>
        </div>
        <span class="st" :class="statusOf(logTask).cls">{{ statusOf(logTask).label }}</span>
        <button class="bClose" aria-label="关闭导入日志" @click="logTask = null">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
          </svg>
        </button>
      </header>
      <div class="lMeta">
        <span>创建 {{ fmtTime(logTask.createTime) }}</span>
        <span>最近状态变更 {{ fmtTime(logTask.updateTime) }}</span>
      </div>
      <div class="lBody">
        <div v-for="name in (logTask.filenames.length ? logTask.filenames : ['未知文件'])" :key="name" class="logRow">
          <span class="st" :class="fileLog(logTask, name).cls">{{ fileLog(logTask, name).label }}</span>
          <div class="fbody">
            <b>{{ name }}</b>
            <span>{{ fileLog(logTask, name).detail }}</span>
          </div>
        </div>
        <p class="tid">完整任务 ID：<code>{{ logTask.taskId }}</code></p>
      </div>
    </aside>
  </div>
</template>

<style scoped>
/* ===== 底部台账抽屉 ===== */
.bsOverlay{position:fixed;inset:0;z-index:79;background:rgba(23,26,33,.35);animation:fadein .18s both}
.bsheet{
  position:fixed;left:0;right:0;bottom:0;z-index:80;height:min(62vh,540px);
  background:#fff;border-radius:16px 16px 0 0;box-shadow:0 -12px 40px rgba(23,26,33,.2);
  display:flex;flex-direction:column;animation:up .32s var(--ease) both;
}
@keyframes up{from{transform:translateY(60px);opacity:0}to{transform:none;opacity:1}}
.bHead{display:flex;align-items:flex-start;gap:12px;padding:16px 20px 12px;border-bottom:1px solid var(--line2)}
.bTitle{flex:1;min-width:0}
.bTitle h2{margin:0;font-size:16.5px;font-weight:800}
.bTitle p{margin:5px 0 0;font-size:12px;color:var(--muted)}
.refresh{flex:none;display:inline-flex;align-items:center;gap:6px;padding:7px 13px;border:1px solid var(--line);border-radius:9px;background:#fff;font:600 12px 'Noto Sans SC',sans-serif;color:var(--ink2);cursor:pointer;transition:border-color .15s,color .15s}
.refresh:hover{border-color:var(--blue);color:var(--blue)}
.refresh.spinning svg{animation:spin .8s linear infinite}
@keyframes spin{to{transform:rotate(360deg)}}
.bClose{flex:none;width:28px;height:28px;border:0;border-radius:99px;background:var(--gray);color:var(--muted);cursor:pointer;display:inline-flex;align-items:center;justify-content:center;transition:background .15s}
.bClose:hover{background:#E3E7EF;color:var(--ink2)}
.err{margin:10px 20px 0;padding:9px 13px;border-radius:10px;background:#FDF1EF;border:1px solid #F1C4BE;font-size:12px;color:#B3261E}
.empty{flex:1;display:flex;align-items:center;justify-content:center;font-size:13px;color:var(--muted)}

/* 任务表格 */
.tWrap{flex:1;min-height:0;overflow:auto;padding:0 8px 8px}
.tTable{width:100%;border-collapse:collapse;font-size:12.5px}
.tTable th{position:sticky;top:0;background:#fff;text-align:left;font-size:11.5px;font-weight:700;color:var(--faint);padding:10px 12px;border-bottom:1px solid var(--line);white-space:nowrap;z-index:1}
.tTable td{padding:10px 12px;border-bottom:1px solid var(--line2);vertical-align:middle;min-width:0}
.tTable tbody tr:hover{background:#FAFBFD}
.tTable tbody tr.sel{background:#F5F7FF}
.tTable .num{white-space:nowrap}
.tTable .num.bad{color:#C63A30;font-weight:700}
.dim{color:var(--muted);font-size:11.5px;white-space:nowrap}
.fname{max-width:320px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;color:var(--ink)}
.fname em{font-style:normal;font-size:11px;color:var(--faint);margin-left:6px}
.tTable .op{text-align:right;white-space:nowrap}
.st{flex:none;font-size:11px;font-weight:700;border-radius:4px;padding:2px 8px;white-space:nowrap;display:inline-block}
.st.ok{background:#E7F4EC;color:#1E7A44}
.st.err{background:#FBEAE8;color:#C63A30}
.st.warn{background:#FDF0E6;color:#B25E00}
.st.run{background:#EAF0FD;color:#3D5CE5}
.st.wait{background:var(--gray);color:var(--muted)}
.logBtn{display:inline-flex;align-items:center;gap:3px;padding:6px 12px;border:1px solid var(--line);border-radius:8px;background:#fff;font:600 12px 'Noto Sans SC',sans-serif;color:var(--blue);cursor:pointer;transition:border-color .15s,background .15s}
.logBtn:hover{border-color:var(--blue);background:#F5F7FF}
.logBtn svg{transition:transform .15s}
.logBtn:hover svg{transform:translateX(2px)}

/* ===== 右侧导入日志抽屉 ===== */
.lOverlay{position:fixed;top:60px;right:0;bottom:0;left:0;z-index:81;background:rgba(23,26,33,.25);animation:fadein .18s both}
.lPanel{
  position:fixed;top:60px;right:0;bottom:0;z-index:82;width:min(420px,94vw);
  background:#fff;box-shadow:-12px 0 40px rgba(23,26,33,.18);
  display:flex;flex-direction:column;padding:20px 20px 14px;box-sizing:border-box;
  animation:right .3s var(--ease) both;overflow-y:auto;
}
@keyframes right{from{transform:translateX(40px);opacity:0}to{transform:none;opacity:1}}
.lHead{display:flex;align-items:flex-start;gap:10px;padding-bottom:12px;border-bottom:1px solid var(--line2)}
.lTitle{flex:1;min-width:0}
.lTitle h2{margin:0;font-size:16px;font-weight:800}
.lTitle p{margin:5px 0 0;font-size:12.5px;color:var(--muted);overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.lMeta{display:flex;gap:14px;margin-top:10px;font-size:11px;color:var(--faint)}
.lBody{margin-top:6px}
.logRow{display:flex;gap:10px;padding:10px 0;border-bottom:1px dashed var(--line2)}
.fbody{flex:1;min-width:0}
.fbody b{display:block;font-size:12.5px;font-weight:600;color:var(--ink);word-break:break-all}
.fbody span{display:block;margin-top:3px;font-size:11.5px;line-height:1.6;color:var(--muted);word-break:break-all}
.tid{margin:12px 0 0;font-size:11px;color:var(--faint)}
.tid code{font-size:11px;color:var(--ink2);background:var(--gray);border-radius:5px;padding:1px 6px;word-break:break-all}
</style>
