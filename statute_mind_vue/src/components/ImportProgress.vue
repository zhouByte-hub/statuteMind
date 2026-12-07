<script setup>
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
</script>

<template>
  <div v-if="job.active" class="impBubble" :class="tone" role="status" @mouseenter="onEnter" @mouseleave="onLeave">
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
      <b>{{ job.name }}<em v-if="sizeTxt" class="num-tab">{{ sizeTxt }}</em></b>
      <span>{{ progressTxt }}</span>
      <i v-if="running" class="bBar"><em :style="{ width: barPct + '%' }"></em></i>
      <!-- 右下角「查看解析日志」：任务创建后（拿到 taskId）显示，打开任务台账并定位本任务 -->
      <span v-if="job.taskId" class="bFoot">
        <button class="bLog" @click="emit('viewLog')">
          查看解析日志
          <svg width="11" height="11" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="m9 6 6 6-6 6" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
        </button>
      </span>
    </span>
    <button v-if="!running" class="bClose" aria-label="关闭导入提示" @click="emit('dismiss')">
      <svg width="12" height="12" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
      </svg>
    </button>
  </div>
</template>

<style scoped>
.impBubble{
  position:fixed;top:72px;right:20px;z-index:70;
  display:flex;align-items:flex-start;gap:10px;width:min(300px, calc(100vw - 40px));
  padding:12px 14px;border-radius:14px;background:#fff;text-align:left;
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
/* 进行中旋转指示 */
.spin{width:12px;height:12px;border-radius:99px;border:2px solid rgba(255,255,255,.35);border-top-color:#fff;display:inline-block;animation:impSpin .8s linear infinite}
@keyframes impSpin{to{transform:rotate(360deg)}}
.bBody{flex:1;min-width:0;display:flex;flex-direction:column;gap:3px}
.bBody b{font-size:13px;font-weight:600;color:var(--ink);overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.bBody b em{font-style:normal;font-weight:400;font-size:11.5px;color:var(--faint)}
.bBody>span{font-size:11.5px;color:var(--muted);line-height:1.5}
/* 右下角查看解析日志入口 */
.bFoot{display:flex;justify-content:flex-end;margin-top:3px}
.bLog{display:inline-flex;align-items:center;gap:3px;border:0;background:none;padding:0;font:600 11.5px 'Noto Sans SC',sans-serif;color:var(--blue);cursor:pointer}
.bLog:hover{color:var(--blue-h);text-decoration:underline}
.bLog svg{transition:transform .15s}
.bLog:hover svg{transform:translateX(2px)}
.bBar{height:4px;border-radius:99px;background:var(--gray);overflow:hidden;margin-top:2px}
.bBar em{display:block;height:100%;background:var(--blue);transition:width .18s linear}
.bClose{flex:none;width:22px;height:22px;border:0;border-radius:99px;background:var(--gray);color:var(--muted);cursor:pointer;display:inline-flex;align-items:center;justify-content:center;transition:background .15s}
.bClose:hover{background:#E3E7EF;color:var(--ink2)}
</style>
