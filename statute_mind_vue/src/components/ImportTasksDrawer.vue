<script setup>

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
</script>

<template>
  <!-- 底部弹出的台账抽屉 -->
  <NDrawer
    :show="open" placement="bottom" :height="520" :auto-focus="false"
    @update:show="v => !v && emit('close')"
  >
    <NDrawerContent closable @close="emit('close')">
      <template #header>
        <div class="hd">
          <h2>导入任务台账</h2>
          <p>共 <b class="num-tab">{{ total }}</b> 条任务{{ running ? ' · 有进行中任务，自动刷新中' : '' }}</p>
        </div>
      </template>
      <template #header-extra>
        <NButton size="small" quaternary :loading="loading" @click="load">
          刷新
        </NButton>
      </template>

      <NSpin :show="loading">
        <NDataTable
          :columns="columns" :data="tasks" size="small"
          :bordered="false" :row-key="r => r.taskId"
          :row-class-name="r => r.taskId === logTask?.taskId ? 'sel-row' : ''"
          :bottom-right-bordered="false"
        >
          <template #empty>
            <NEmpty description="暂无导入任务 —— 到「知识库」上传文档后，任务会记录在这里" />
          </template>
        </NDataTable>
        <p v-if="errMsg" class="err" role="alert">{{ errMsg }}</p>
      </NSpin>

      <template #footer>
        <NPagination
          :page="page" :page-count="Math.max(1, Math.ceil(total / size))"
          :item-count="total" :page-size="size"
          :simple="true" @update:page="onPageChange"
        />
      </template>
    </NDrawerContent>
  </NDrawer>

  <!-- 右侧弹出的导入日志抽屉 -->
  <NDrawer
    :show="!!logTask" placement="right" :width="420" :auto-focus="false"
    @update:show="v => !v && (logTask = null)"
  >
    <NDrawerContent v-if="logTask" closable @close="logTask = null">
      <template #header>
        <div class="hd">
          <h2>导入日志</h2>
          <p :title="logTask.filenames.join('、')">{{ logTask.filenames.join('、') || '未知文件' }}</p>
        </div>
      </template>
      <div class="lMeta">
        <NTag size="small" bordered round>{{ logTask.taskStatus || '—' }}</NTag>
        <span class="num-tab">创建 {{ fmtTime(logTask.createTIme) }}</span>
        <span class="num-tab">更新 {{ fmtTime(logTask.updateTime) }}</span>
      </div>
      <div class="lBody">
        <div v-for="name in (logTask.filenames.length ? logTask.filenames : ['未知文件'])" :key="name" class="logRow">
          <NTag :type="fileLog(logTask, name).type" size="small" bordered round>{{ fileLog(logTask, name).label }}</NTag>
          <div class="fbody">
            <b>{{ name }}</b>
            <span>{{ fileLog(logTask, name).detail }}</span>
          </div>
        </div>
        <p class="tid">完整任务 ID：<code>{{ logTask.taskId }}</code></p>
      </div>
    </NDrawerContent>
  </NDrawer>
</template>

<style scoped>
/* 抽屉头部标题组 */
.hd h2{margin:0;font-size:16.5px;font-weight:800;color:var(--ink)}
.hd p{margin:4px 0 0;font-size:12px;color:var(--muted)}
.err{margin:10px 0 0;padding:9px 13px;border-radius:10px;background:#FDF1EF;border:1px solid #F1C4BE;font-size:12px;color:#B3261E}

/* 选中行高亮（日志抽屉打开时对应任务） */
:deep(.sel-row td){background:#F5F7FF !important}

/* 右侧日志抽屉 */
.lMeta{display:flex;align-items:center;gap:12px;margin-bottom:10px}
.lMeta span{font-size:11px;color:var(--faint)}
.logRow{display:flex;gap:10px;padding:10px 0;border-bottom:1px dashed var(--line2);align-items:flex-start}
.logRow :deep(.n-tag){flex:none;margin-top:1px}
.fbody{flex:1;min-width:0}
.fbody b{display:block;font-size:12.5px;font-weight:600;color:var(--ink);word-break:break-all}
.fbody span{display:block;margin-top:3px;font-size:11.5px;line-height:1.6;color:var(--muted);word-break:break-all}
.tid{margin:14px 0 0;font-size:11px;color:var(--faint)}
.tid code{font-size:11px;color:var(--ink2);background:var(--gray);border-radius:5px;padding:1px 6px;word-break:break-all}
</style>
