<script setup>
/**
 * 导入进度组件：右上角悬浮气泡 + 解析进度抽屉
 * - 气泡：上传 / 解析期间常驻右上角展示进度，点击可展开抽屉；成功后绿色打勾并自动消失
 * - 抽屉：五步流水线（分片上传 → 合并校验 → 创建导入任务 → 解析入库 → 进入知识库），
 *   进入异步解析阶段自动弹出，轮询后端任务状态展示解析推进情况
 */
import { computed, onBeforeUnmount, ref, watch } from 'vue'

const props = defineProps({
  /** 导入任务状态对象（由 LibraryView 驱动）：{ active, phase, pct, txt, name, size, taskId, taskStatus, failedCount, msg, startedAt, parseAt, endAt, errPhase } */
  job: { type: Object, required: true }
})
const emit = defineEmits(['dismiss'])

const open = ref(false)
const now = ref(Date.now())
let tickTimer = null
let dismissTimer = null

const RUNNING = ['upload', 'merge', 'task', 'parse']
const running = computed(() => RUNNING.includes(props.job.phase))

/* 进入异步解析阶段自动弹出抽屉；成功后气泡停留数秒自动消失（失败保留，需手动关闭） */
watch(() => props.job.phase, (p, old) => {
  if(p === 'parse' && old !== 'parse') open.value = true
  clearTimeout(dismissTimer)
  if(p === 'done') dismissTimer = setTimeout(() => emit('dismiss'), 8000)
})

/* 抽屉展开且解析进行中时，每秒刷新一次耗时展示 */
watch([open, () => props.job.phase], ([o, p]) => {
  clearInterval(tickTimer)
  tickTimer = null
  if(o && RUNNING.includes(p)){
    tickTimer = setInterval(() => { now.value = Date.now() }, 1000)
  }
}, { immediate: true })

function onKey(e){
  if(e.key === 'Escape' && open.value) open.value = false
}
watch(open, o => {
  if(o) window.addEventListener('keydown', onKey)
  else window.removeEventListener('keydown', onKey)
})
onBeforeUnmount(() => {
  clearInterval(tickTimer)
  clearTimeout(dismissTimer)
  window.removeEventListener('keydown', onKey)
})

const sizeTxt = computed(() => props.job.size ? `${(props.job.size / 1048576).toFixed(1)} MB` : '')

/** 解析阶段耗时（秒） */
const parseElapsed = computed(() => {
  if(!props.job.parseAt) return ''
  const end = props.job.endAt || now.value
  const s = Math.max(0, Math.round((end - props.job.parseAt) / 1000))
  return s >= 60 ? `${Math.floor(s / 60)} 分 ${s % 60} 秒` : `${s} 秒`
})

/** 解析入库步骤状态文案 */
const parseMeta = computed(() => {
  const j = props.job
  if(j.phase === 'error' && j.errPhase === 'parse') return '解析任务执行失败'
  if(j.phase === 'done' && j.taskStatus === 'END') return j.failedCount > 0 ? `解析完成 · ${j.failedCount} 个文件失败` : `解析完成 · 耗时 ${parseElapsed.value}`
  if(j.taskStatus === 'UN_INVOKE') return '解析任务排队中，等待后端调度…'
  if(j.taskStatus === 'INVOKE' || j.phase === 'parse') return `后端解析中（已耗时 ${parseElapsed.value || '0 秒'}）· 解析文档 → 内容分片 → 向量化 → 持久化`
  return '等待前置步骤完成'
})

const steps = computed(() => {
  const j = props.job
  const idx = { upload: 0, merge: 1, task: 2, parse: 3, done: 4 }
  const cur = j.phase === 'error' ? (j.errPhase === 'parse' ? 3 : 0) : idx[j.phase]
  const st = i => {
    if(j.phase === 'error') return i < cur ? 'done' : (i === cur ? 'error' : 'pending')
    if(i < cur) return 'done'
    if(i === cur) return i === 3 ? (j.phase === 'done' ? 'done' : 'active') : 'active'
    return 'pending'
  }
  const s4 = st(4)
  return [
    { name: '分片上传', state: st(0), meta: j.phase === 'upload' ? `${j.txt} · ${j.pct}%` : `${sizeTxt.value || ''} · 5MB/片 · 断点续传`.trim() },
    { name: '合并校验', state: st(1), meta: '合并分片并做 MD5 完整性校验' },
    { name: '创建导入任务', state: st(2), meta: j.taskId ? `任务 ID：${String(j.taskId).slice(0, 12)}…` : '提交后端异步解析队列' },
    { name: '解析入库', state: st(3), meta: parseMeta.value },
    { name: '进入知识库检索', state: s4 === 'done' && j.failedCount > 0 ? 'warn' : s4, meta: s4 === 'done' ? '条目已可被「法条检索」与「行为判断」引用' : '解析完成后自动出现在知识库列表' }
  ]
})

const tone = computed(() => props.job.phase === 'done' ? 'ok' : props.job.phase === 'error' ? 'err' : 'run')

/** 解析失败明细：msg 为 filename → 错误信息 的 JSON，截断展示 */
const msgTxt = computed(() => {
  const m = props.job.msg || ''
  return m.length > 160 ? m.slice(0, 160) + '…' : m
})
</script>

<template>
  <!-- 右上角悬浮气泡：进行中蓝色 / 成功绿色 / 失败红色；点击展开抽屉 -->
  <div v-if="job.active" class="impBubble" :class="tone" role="status" @click="open = !open">
    <span class="bIco" aria-hidden="true">
      <svg v-if="tone === 'ok'" width="16" height="16" viewBox="0 0 24 24" fill="none">
        <path d="m5 13 4 4L19 7" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/>
      </svg>
      <svg v-else-if="tone === 'err'" width="16" height="16" viewBox="0 0 24 24" fill="none">
        <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
      </svg>
      <i v-else class="spin"></i>
    </span>
    <span class="bBody">
      <b>{{ job.name }}</b>
      <span>{{ job.txt }}</span>
      <i v-if="running && job.phase !== 'parse'" class="bBar"><em :style="{ width: job.pct + '%' }"></em></i>
    </span>
    <button v-if="!running" class="bClose" aria-label="关闭导入提示" @click.stop="emit('dismiss')">
      <svg width="12" height="12" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
      </svg>
    </button>
  </div>

  <!-- 解析进度抽屉：五步流水线时间轴 -->
  <div v-if="open" class="dOverlay" @click.self="open = false">
    <aside class="dPanel" role="dialog" aria-label="导入解析进度">
      <header class="dHead">
        <div class="dHeadTxt">
          <h2>导入解析进度</h2>
          <p>{{ job.name }}<template v-if="sizeTxt"> · {{ sizeTxt }}</template></p>
        </div>
        <button class="dClose" aria-label="关闭进度抽屉" @click="open = false">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
          </svg>
        </button>
      </header>
      <ol class="dSteps">
        <li v-for="(s, i) in steps" :key="s.name" :class="s.state">
          <span class="sDot" aria-hidden="true">
            <svg v-if="s.state === 'done' || s.state === 'warn'" width="12" height="12" viewBox="0 0 24 24" fill="none">
              <path d="m5 13 4 4L19 7" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round"/>
            </svg>
            <svg v-else-if="s.state === 'error'" width="12" height="12" viewBox="0 0 24 24" fill="none">
              <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"/>
            </svg>
            <i v-else-if="s.state === 'active'" class="spin"></i>
            <b v-else class="num-tab">{{ i + 1 }}</b>
          </span>
          <div class="sBody">
            <b>{{ s.name }}<em v-if="s.state === 'warn'" class="sWarnTag">部分失败</em></b>
            <span>{{ s.meta }}</span>
          </div>
        </li>
      </ol>
      <p v-if="msgTxt" class="dErr" role="alert">{{ msgTxt }}</p>
      <footer class="dFoot">
        解析入库为后端异步任务（解析 → 分片 → 向量化 → 持久化），完成后条目自动出现在知识库列表；本抽屉可随时点击右上角气泡再次打开。
      </footer>
    </aside>
  </div>
</template>

<style scoped>
/* ===== 右上角气泡 ===== */
.impBubble{
  position:fixed;top:72px;right:20px;z-index:70;
  display:flex;align-items:flex-start;gap:10px;width:min(300px, calc(100vw - 40px));
  padding:12px 14px;border-radius:14px;background:#fff;cursor:pointer;text-align:left;
  border:1px solid var(--line);box-shadow:0 10px 32px rgba(23,26,33,.16);
  animation:impDrop .35s var(--ease) both;transition:border-color .2s,box-shadow .2s;
}
.impBubble:hover{box-shadow:0 14px 36px rgba(23,26,33,.2)}
.impBubble.run{border-color:#B9C7F5}
.impBubble.ok{border-color:#BFDFCB}
.impBubble.err{border-color:#F1B9B4}
@keyframes impDrop{from{opacity:0;transform:translateY(-12px)}to{opacity:1;transform:none}}
.bIco{flex:none;width:26px;height:26px;border-radius:99px;display:inline-flex;align-items:center;justify-content:center;color:#fff}
.impBubble.run .bIco{background:var(--blue)}
.impBubble.ok .bIco{background:#1E7B4F}
.impBubble.err .bIco{background:#D93025}
/* 解析中旋转指示 */
.spin{width:12px;height:12px;border-radius:99px;border:2px solid rgba(255,255,255,.35);border-top-color:#fff;display:inline-block;animation:impSpin .8s linear infinite}
@keyframes impSpin{to{transform:rotate(360deg)}}
.bBody{flex:1;min-width:0;display:flex;flex-direction:column;gap:3px}
.bBody b{font-size:13px;font-weight:600;color:var(--ink);overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.bBody>span{font-size:11.5px;color:var(--muted);line-height:1.5}
.bBar{height:4px;border-radius:99px;background:var(--gray);overflow:hidden;margin-top:2px}
.bBar em{display:block;height:100%;background:var(--blue);transition:width .18s linear}
.bClose{flex:none;width:22px;height:22px;border:0;border-radius:99px;background:var(--gray);color:var(--muted);cursor:pointer;display:inline-flex;align-items:center;justify-content:center;transition:background .15s}
.bClose:hover{background:#E3E7EF;color:var(--ink2)}

/* ===== 抽屉 ===== */
/* 顶栏（60px，z-index 100）之下展开，避免抽屉头部被遮挡 */
.dOverlay{position:fixed;top:60px;right:0;bottom:0;left:0;z-index:79;background:rgba(23,26,33,.28);animation:fadein .18s both}
.dPanel{
  position:fixed;top:60px;right:0;bottom:0;z-index:80;width:min(400px, 94vw);
  background:#fff;box-shadow:-12px 0 40px rgba(23,26,33,.18);
  display:flex;flex-direction:column;padding:22px 22px 16px;box-sizing:border-box;
  animation:impSlide .3s var(--ease) both;overflow-y:auto;
}
@keyframes impSlide{from{transform:translateX(40px);opacity:0}to{transform:none;opacity:1}}
.dHead{display:flex;align-items:flex-start;gap:12px;padding-bottom:14px;border-bottom:1px solid var(--line2)}
.dHeadTxt{flex:1;min-width:0}
.dHead h2{margin:0;font-size:17px;font-weight:800}
.dHead p{margin:5px 0 0;font-size:12.5px;color:var(--muted);overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.dClose{flex:none;width:28px;height:28px;border:0;border-radius:99px;background:var(--gray);color:var(--muted);cursor:pointer;display:inline-flex;align-items:center;justify-content:center;transition:background .15s}
.dClose:hover{background:#E3E7EF;color:var(--ink2)}

/* 五步流水线时间轴 */
.dSteps{list-style:none;margin:14px 0 0;padding:0}
.dSteps li{position:relative;display:flex;gap:12px;padding:0 0 22px 0}
.dSteps li::before{content:"";position:absolute;left:12px;top:26px;bottom:2px;width:2px;background:var(--line)}
.dSteps li:last-child::before{display:none}
.sDot{
  position:relative;z-index:1;flex:none;width:26px;height:26px;border-radius:99px;
  display:inline-flex;align-items:center;justify-content:center;
  border:2px solid var(--line);background:#fff;color:var(--faint);font-size:11.5px;font-weight:700;box-sizing:border-box;
}
.dSteps li.done .sDot{border-color:#1E7B4F;background:#1E7B4F;color:#fff}
.dSteps li.warn .sDot{border-color:#C77700;background:#C77700;color:#fff}
.dSteps li.active .sDot{border-color:var(--blue);background:#F5F7FF;color:var(--blue)}
.dSteps li.active .spin{border-color:#C9D6F8;border-top-color:var(--blue)}
.dSteps li.error .sDot{border-color:#D93025;background:#D93025;color:#fff}
.sBody{flex:1;min-width:0;padding-top:2px}
.sBody b{display:flex;align-items:center;gap:8px;font-size:13.5px;font-weight:600;color:var(--faint);transition:color .2s}
.sBody span{display:block;margin-top:3px;font-size:12px;line-height:1.6;color:var(--faint)}
.dSteps li.done .sBody b,.dSteps li.warn .sBody b,.dSteps li.active .sBody b,.dSteps li.error .sBody b{color:var(--ink)}
.dSteps li.done .sBody span,.dSteps li.warn .sBody span,.dSteps li.active .sBody span{color:var(--muted)}
.dSteps li.error .sBody span{color:#D93025}
.sWarnTag{font-style:normal;font-size:10.5px;font-weight:700;color:#C77700;background:#FFF4E0;border-radius:99px;padding:1px 8px}
.dErr{margin:4px 0 0;padding:10px 12px;border-radius:10px;background:#FDF1EF;border:1px solid #F1C4BE;font-size:12px;line-height:1.7;color:#B3261E;word-break:break-all}
.dFoot{margin-top:auto;padding-top:14px;border-top:1px solid var(--line2);font-size:11.5px;line-height:1.7;color:var(--faint)}
</style>
