<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ChipsRow from '@/components/ChipsRow.vue'
import LibRow from '@/components/LibRow.vue'
import ImportProgress from '@/components/ImportProgress.vue'
import { store } from '@/store/app'
import { useNav } from '@/composables/useNav'
import { CATS, STATUTES, statuteDetail } from '@/data/mock'
import { supportExtensions, uploadDocument, importTaskStatus } from '@/api/import'
import { beginTask } from '@/monitor/metrics'

const route = useRoute()
const router = useRouter()
const { openSearch, openStatute } = useNav()

const over = ref(false)
const uploading = ref(false)
const fileEl = ref(null)
const flashSeqs = reactive({}) // 条目 id → 定位高亮触发序号

/* 导入任务状态：驱动右上角气泡与解析进度抽屉（ImportProgress 组件） */
const job = reactive({
  active: false,      // 气泡可见
  phase: 'idle',      // upload | merge | task | parse | done | error | idle
  errPhase: '',       // 失败发生所在阶段（upload / parse），用于抽屉定位失败步骤
  pct: 0,             // 上传进度 0-100
  txt: '',
  name: '',
  size: 0,
  taskId: '',
  taskStatus: '',     // 后端任务状态：UN_INVOKE / INVOKE / END / ERROR
  failedCount: 0,
  msg: '',
  startedAt: 0,
  parseAt: 0,         // 进入异步解析的时间戳（抽屉耗时统计用）
  endAt: 0
})

/** 后端解析状态轮询：每 2s 一次，END / ERROR 时停止 */
let pollTimer = null
function stopPoll(){ clearInterval(pollTimer); pollTimer = null }
function pollTask(taskId){
  stopPoll()
  pollTimer = setInterval(async () => {
    try{
      const s = await importTaskStatus(taskId)
      job.taskStatus = s.taskStatus || ''
      job.failedCount = s.failedCount || 0
      job.msg = s.msg || ''
      if(s.taskStatus === 'INVOKE'){
        job.phase = 'parse'
        job.txt = '后端解析中：解析文档 → 内容分片 → 向量化 → 持久化'
      }else if(s.taskStatus === 'END' || s.taskStatus === 'ERROR'){
        stopPoll()
        job.endAt = Date.now()
        if(s.taskStatus === 'END'){
          job.phase = 'done'
          job.txt = s.failedCount > 0 ? `解析完成，${s.failedCount} 个文件解析失败` : '解析完成，条目已进入知识库'
        }else{
          job.phase = 'error'
          job.errPhase = 'parse'
          job.txt = '解析任务执行失败'
        }
      }else{
        job.phase = 'parse'
        job.txt = '解析任务排队中，等待后端调度…'
      }
    }catch{ /* 网络抖动忽略，等待下一轮 */ }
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
  stopPoll()
  Object.assign(job, {
    active: true, phase: 'upload', errPhase: '', pct: 0, txt: '准备上传…',
    name: file.name, size: file.size, taskId: '', taskStatus: '',
    failedCount: 0, msg: '', startedAt: Date.now(), parseAt: 0, endAt: 0
  })
  try{
    const r = await uploadDocument(file, {
      onHash: p => { job.phase = 'upload'; job.pct = Math.round(p * 8); job.txt = `计算文件指纹 ${Math.round(p * 100)}%` },
      onChunk: (done, total) => { job.phase = 'upload'; job.pct = 8 + Math.round((done / total) * 82); job.txt = `分片上传 ${done}/${total} · ${(file.size / 1048576).toFixed(1)}MB` },
      onStage: s => {
        if(s.includes('合并')) job.phase = 'merge'
        else if(s.includes('创建')) job.phase = 'task'
        job.pct = Math.max(job.pct, 90)
        job.txt = s
      }
    })
    job.pct = 100
    job.taskId = r.taskId
    job.phase = 'parse'
    job.parseAt = Date.now()
    job.txt = '解析任务已提交，等待后端调度…'
    store.applyUpload()
    if(store.catFilter !== '全部' && store.catFilter !== '导入') store.setFilter('全部')
    store.uploaded.forEach(u => flashRow(u.id))
    end('success', '导入任务已创建')
    pollTask(r.taskId) // 轮询后端异步解析状态，驱动气泡与抽屉
  }catch(e){
    stopPoll()
    job.phase = 'error'
    job.errPhase = 'upload'
    job.endAt = Date.now()
    job.txt = `上传失败：${e.message || e}`
    end('failed', String(e.message || e))
  }finally{
    uploading.value = false
  }
}
/** 气泡上的关闭按钮：隐藏气泡（抽屉保留，可再次通过重新导入唤起） */
function dismissJob(){ job.active = false }
onBeforeUnmount(() => {
  stopPoll()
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
</script>

<template>
  <section class="vlib" aria-label="知识库">
    <div class="libWrap">
      <div class="libHeadRow">
        <h1>知识库</h1>
        <!-- 知识库内容搜索框（本地过滤当前列表） -->
        <div class="libSearch">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <circle cx="11" cy="11" r="7" stroke="currentColor" stroke-width="2"/>
            <path d="m20 20-3.5-3.5" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
          </svg>
          <input v-model="q" type="search" placeholder="搜索知识库：法规名 / 条号 / 主题 / 关键词 / 正文" aria-label="搜索知识库内容">
          <button v-if="q" class="clr" aria-label="清空搜索" @click="q = ''">
            <svg width="12" height="12" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
            </svg>
          </button>
        </div>
        <!-- ≤1200px 右栏隐藏时的上传入口兜底 -->
        <button
          class="drop dropN" aria-label="上传文档扩充知识库"
          @click="openModal"
          @dragover.prevent="over = true" @dragenter.prevent="over = true"
          @dragleave.prevent="over = false" @drop.prevent="onDrop"
        >
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M12 16V5m0 0 4 4m-4-4-4 4" stroke="#4E6EF2" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M4 15v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3" stroke="#4E6EF2" stroke-width="2" stroke-linecap="round"/>
          </svg>
          <span>上传文档<span>点击或拖入</span></span>
        </button>
      </div>
      <p class="libMeta">
        精选内置 <b class="num-tab">{{ STATUTES.length }}</b> 条真实条文节引 + 导入 <b class="num-tab">{{ store.uploaded.length }}</b> 条演示条目，可被「法条检索」与「行为判断」引用；上传经后端分片直传，解析入库为异步任务。
      </p>
      <ChipsRow class="catChips" :items="catItems" align="start" @select="it => store.setFilter(it.value)" />
      <p class="meta">
        <template v-if="q.trim()">搜索“{{ q.trim() }}” · 命中 <b class="num-tab">{{ filtered.length }}</b> 条</template>
        <template v-else>{{ store.catFilter === '全部' ? `按法规分类 · ${rows.length} 组` : store.catFilter }} · 共 {{ filtered.length }} 条 · 演示数据</template>
      </p>
      <!-- 搜索无命中空态 -->
      <div v-if="q.trim() && !rows.length" class="empty">
        未找到与“{{ q.trim() }}”相关的内容，换个关键词试试
      </div>
      <div v-for="g in rows" :key="g.name" class="lgroup">
        <h2>{{ g.name }}<span class="num-tab">{{ g.items.length }} 条</span></h2>
        <LibRow v-for="r in g.items" :key="r.s.id" :s="r.s" :index="r.i" :flash-seq="flashSeqs[r.s.id] || 0" />
      </div>
    </div>

    <!-- 右侧栏（宽屏显示）：上传入口 + 分类分布 + 重点条文 + 上传指引 -->
    <aside class="rail" aria-label="知识库分类与指引">
      <div class="railIn">
        <!-- 上传文档入口（位于分类分布上方） -->
        <button
          class="drop" :class="{ over }" aria-label="上传文档扩充知识库"
          @click="openModal"
          @dragover.prevent="over = true" @dragenter.prevent="over = true"
          @dragleave.prevent="over = false" @drop.prevent="onDrop"
        >
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M12 16V5m0 0 4 4m-4-4-4 4" stroke="#4E6EF2" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M4 15v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3" stroke="#4E6EF2" stroke-width="2" stroke-linecap="round"/>
          </svg>
          <span>上传文档，扩充知识库<span>点击填写上传信息或拖入文件</span></span>
        </button>
        <div class="card">
          <h2>分类分布</h2>
          <button v-for="c in distItems" :key="c.name" class="navrow" @click="store.setFilter(c.name)">
            <b>{{ c.name }}</b><span class="cnt num-tab">{{ c.n }} 条</span>
          </button>
        </div>
        <div class="card">
          <h2>最新法规条文</h2>
          <div class="tl">
            <div v-for="g in tlGroups" :key="g.year" class="tlyear">
              <span class="tly num-tab">{{ g.year }}</span>
              <button v-for="s in g.items" :key="s.id" class="tlrow" @click="openStatute(s.id)">
                <b>{{ s.law }}{{ s.art }}</b>
                <em class="num-tab">{{ s.date }}</em>
              </button>
            </div>
          </div>
        </div>
        <div class="card">
          <h2>上传指引</h2>
          <p class="gr"><b>支持格式</b>{{ allowedExt.map(e => e.toUpperCase()).join(' · ') }}</p>
          <p class="gr"><b>上传方式</b>点击选择，或直接拖入文件</p>
          <p class="gr"><b>入库流程</b>分片直传 → 合并校验 → 异步解析入库</p>
          <p class="gcap">当前 内置 {{ STATUTES.length }} 条 · 导入 {{ store.uploaded.length }} 条 · 文档经解析、切分后进入检索与判断链路</p>
        </div>
      </div>
    </aside>

    <!-- 上传拟态框：文件上传区 + 类型下拉框 + 描述框，右下角取消/上传 -->
    <div v-if="showUp" class="mOverlay" @click.self="closeModal">
      <div class="modal" role="dialog" aria-modal="true" aria-label="上传文档">
        <h2 class="mTitle">上传文档</h2>
        <!-- 文件上传区：点击选择或拖入 -->
        <button
          class="mDrop" :class="{ over: mOver, filled: picked }"
          @click="pickFile"
          @dragover.prevent="mOver = true" @dragenter.prevent="mOver = true"
          @dragleave.prevent="mOver = false" @drop.prevent="onModalDrop"
        >
          <svg width="26" height="26" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M12 16V5m0 0 4 4m-4-4-4 4" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M4 15v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
          </svg>
          <template v-if="picked">
            <b>{{ picked.name }}</b>
            <span class="num-tab">{{ (picked.size / 1024).toFixed(1) }} KB · 点击可重新选择</span>
          </template>
          <template v-else>
            <b>点击选择或拖入文件</b>
            <span>支持 {{ allowedExt.map(e => e.toUpperCase()).join(' · ') }}</span>
          </template>
        </button>
        <p v-if="extErr" class="mErr" role="alert">{{ extErr }}</p>
        <input ref="fileEl" type="file" :accept="allowedExt.map(e => '.' + e).join(',')" class="filePick" aria-hidden="true" tabindex="-1" @change="onModalPick">
        <!-- 类型下拉框（自绘：按钮 + 浮层选项列表） -->
        <div class="mField">
          <span id="upTypeLab">文档类型</span>
          <div ref="typeWrap" class="mSelect">
            <button type="button" class="mSelectBtn" aria-haspopup="listbox" :aria-expanded="typeOpen" aria-labelledby="upTypeLab" @click="typeOpen = !typeOpen">
              {{ upType }}
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true" :class="{ rot: typeOpen }">
                <path d="m6 9 6 6 6-6" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
              </svg>
            </button>
            <ul v-if="typeOpen" class="mSelectList" role="listbox" aria-labelledby="upTypeLab">
              <li v-for="t in typeItems" :key="t">
                <button type="button" role="option" :aria-selected="t === upType" :class="{ on: t === upType }" @click="pickType(t)">
                  {{ t }}
                  <svg v-if="t === upType" width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <path d="m5 13 4 4L19 7" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
                  </svg>
                </button>
              </li>
            </ul>
          </div>
        </div>
        <!-- 描述框 -->
        <label class="mField">
          <span>文档描述</span>
          <textarea v-model="upDesc" rows="3" maxlength="120" placeholder="一句话说明文档内容，便于后续检索（可选）" aria-label="文档描述"></textarea>
        </label>
        <div class="mFoot">
          <span class="mHint">{{ picked && !extErr ? '5MB 一片 · 断点续传 · 合并后 MD5 校验' : (picked ? '请更换受支持的文件格式' : '请先选择要上传的文件') }}</span>
          <div class="mBtns">
            <button class="btnGhost" @click="closeModal">取消</button>
            <button class="btnPri" :disabled="!picked || !!extErr || uploading" @click="confirmUpload">上传</button>
          </div>
        </div>
      </div>
    </div>

    <!-- 导入进度：右上角悬浮气泡 + 解析进度抽屉 -->
    <ImportProgress :job="job" @dismiss="dismissJob" />
  </section>
</template>

<style scoped>
/* 宽屏两列：主列 + 右侧统计栏，整组居中；外缘留白吸收超宽屏 */
.vlib{display:grid;grid-template-columns:minmax(460px,760px) 320px;column-gap:24px;justify-content:center;padding:0 20px;animation:fadein .25s both}
.vlib>.libWrap{grid-column:1;min-width:0}
.vlib>.rail{grid-column:2;min-width:0}
/* railIn 上边距对齐主列 padding-top：主列变矮（小分类）行高塌缩、sticky 无余量时按钮不顶格 */
.railIn{margin-top:34px;position:sticky;top:84px;display:flex;flex-direction:column;gap:16px;animation:rise .5s var(--ease) both}
.card{background:#fff;border:1px solid var(--line);border-radius:12px;padding:14px 16px}
.card h2{margin:0 0 6px;font-size:13px;font-weight:700;color:var(--ink2)}
.navrow{display:flex;align-items:center;gap:8px;width:100%;padding:7px 8px;border-radius:8px;font-size:13.5px;color:var(--ink2);transition:background .15s}
.navrow b{font-weight:500;flex:none}
.navrow .cnt{margin-left:auto;font-size:11.5px;color:var(--faint);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.navrow:hover{background:var(--gray)}
/* 最新法规条文垂直时间轴 */
.tl{position:relative;margin-top:8px;padding-left:20px}
.tl::before{content:"";position:absolute;left:6px;top:10px;bottom:10px;width:2px;background:var(--line)}
.tly{display:inline-block;margin:10px 0 2px;padding:1px 8px;border-radius:99px;background:var(--gray);font-size:11px;font-weight:700;color:var(--ink2);position:relative}
.tly::before{content:"";position:absolute;left:-19px;top:50%;transform:translateY(-50%);width:8px;height:8px;border-radius:99px;background:var(--blue);border:2px solid #fff;box-sizing:content-box}
.tlrow{display:flex;align-items:center;gap:8px;width:100%;padding:5px 6px;border-radius:8px;font-size:12.5px;color:var(--ink2);transition:background .15s}
.tlrow b{font-weight:600;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.tlrow em{font-style:normal;margin-left:auto;flex:none;font-size:11px;color:var(--faint)}
.tlrow:hover{background:var(--gray)}
.gr{display:flex;gap:10px;margin:0;padding:4px 0;font-size:12.5px;line-height:1.7;color:var(--muted)}
.gr b{flex:none;font-weight:600;color:var(--ink2)}
.gcap{margin:0 0 4px;font-size:11.5px;line-height:1.7;color:var(--faint)}

.libWrap{max-width:760px;margin:0 auto;padding:34px 20px 80px}
.libHeadRow{display:flex;align-items:center;gap:14px;flex-wrap:wrap;animation:rise .5s var(--ease) both}
.libHeadRow h1{font-size:24px;font-weight:900}
/* 知识库内容搜索框 */
.libSearch{flex:0 1 50%;margin-left:auto;min-width:220px;display:flex;align-items:center;gap:8px;border:1.5px solid var(--line);border-radius:10px;background:#fff;padding:8px 12px;color:var(--muted);transition:border-color .15s,box-shadow .15s}
.libSearch:focus-within{border-color:var(--blue);box-shadow:0 0 0 3px rgba(78,110,242,.12)}
.libSearch input{flex:1;min-width:0;border:0;outline:none;font:400 13.5px 'Noto Sans SC',sans-serif;color:var(--ink);background:none}
.libSearch input::placeholder{color:var(--faint)}
.libSearch input::-webkit-search-cancel-button{display:none}
.libSearch .clr{flex:none;display:inline-flex;align-items:center;justify-content:center;width:20px;height:20px;border:0;border-radius:99px;background:var(--gray);color:var(--muted);cursor:pointer;transition:background .15s}
.libSearch .clr:hover{background:#E3E7EF;color:var(--ink2)}
/* 上传入口按钮：宽屏在右栏顶部满宽，≤1200px 在标题行兜底显示 */
.drop{display:inline-flex;align-items:center;gap:10px;border:1.5px dashed #C9CED8;border-radius:10px;background:#fff;padding:9px 16px;font:600 13px 'Noto Sans SC',sans-serif;color:var(--ink2);text-align:left;transition:border-color .2s,background .2s}
.rail .drop{width:100%;box-sizing:border-box}
.rail .drop:hover,.rail .drop.over{border-color:var(--blue);border-style:solid;background:#F5F7FF}
.drop:hover,.drop.over{border-color:var(--blue);background:#F5F7FF}
.drop span{display:block;font-size:11px;font-weight:400;color:var(--muted);margin-top:1px}
/* 窄屏兜底按钮与响应式降级：须位于 .drop 之后声明以正确覆盖 display */
.dropN{display:none}
/* ≤1200px 降级：侧栏隐藏，恢复主列居中布局，上传入口兜底显示在标题行 */
@media (max-width:1200px){
  .vlib{display:block;padding:0}
  .rail{display:none}
  .dropN{display:inline-flex;margin-left:auto}
}
.empty{margin:36px 0;text-align:center;font-size:13.5px;color:var(--muted)}
.libMeta{margin-top:12px;font-size:13px;color:var(--muted);line-height:1.8;animation:rise .5s .06s var(--ease) both}
.catChips{justify-content:flex-start;margin:20px 0 6px;border-bottom:1px solid var(--line);padding-bottom:14px}
.lgroup h2{font-size:14px;font-weight:800;margin:24px 0 2px;display:flex;align-items:center;gap:8px}
.lgroup h2::before{content:"";width:4px;height:14px;border-radius:2px;background:var(--blue)}
.lgroup h2 span{font-size:12px;color:var(--muted);font-weight:500}
@media (max-width:760px){.libHeadRow .drop{margin-left:0}}

/* 上传拟态框 */
.mOverlay{position:fixed;inset:0;z-index:60;background:rgba(23,26,33,.45);backdrop-filter:blur(2px);display:flex;align-items:center;justify-content:center;padding:20px;animation:fadein .18s both}
.modal{width:min(460px,100%);background:#fff;border-radius:14px;padding:20px 22px 16px;box-shadow:0 18px 50px rgba(23,26,33,.22);animation:rise .28s var(--ease) both}
.mTitle{margin:0 0 14px;font-size:17px;font-weight:800}
.mDrop{display:flex;flex-direction:column;align-items:center;gap:4px;width:100%;padding:22px 14px;border:1.5px dashed #C9CED8;border-radius:10px;background:#FAFBFD;color:var(--blue);font:inherit;text-align:center;cursor:pointer;transition:border-color .2s,background .2s}
.mDrop:hover,.mDrop.over{border-color:var(--blue);background:#F5F7FF}
.mDrop.filled{border-style:solid;border-color:var(--blue);background:#F5F7FF;color:var(--ink2)}
.mDrop b{font-size:13.5px;font-weight:600;color:var(--ink);max-width:100%;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.mDrop span{font-size:11.5px;color:var(--muted)}
.mErr{margin:8px 0 0;font-size:12px;line-height:1.6;color:#D93025}
.mField{display:flex;flex-direction:column;gap:6px;margin-top:14px}
.mField>span{font-size:12.5px;font-weight:600;color:var(--ink2)}
.mField textarea{width:100%;border:1px solid var(--line);border-radius:8px;padding:8px 10px;font:400 13px 'Noto Sans SC',sans-serif;color:var(--ink);background:#fff;transition:border-color .15s;box-sizing:border-box;resize:vertical;min-height:64px;line-height:1.6}
.mField textarea:focus{outline:none;border-color:var(--blue)}
/* 自绘类型下拉框 */
.mSelect{position:relative}
.mSelectBtn{display:flex;align-items:center;justify-content:space-between;gap:8px;width:100%;padding:8px 12px;border:1px solid var(--line);border-radius:8px;background:#fff;font:500 13px 'Noto Sans SC',sans-serif;color:var(--ink);cursor:pointer;transition:border-color .15s,box-shadow .15s}
.mSelectBtn:hover{border-color:#B9C2D4}
.mSelectBtn svg{color:var(--muted);transition:transform .18s}
.mSelectBtn svg.rot{transform:rotate(180deg);color:var(--blue)}
.mSelectBtn:focus-visible{outline:none;border-color:var(--blue);box-shadow:0 0 0 3px rgba(78,110,242,.14)}
.mSelectList{position:absolute;left:0;right:0;top:calc(100% + 6px);z-index:5;margin:0;padding:5px;list-style:none;background:#fff;border:1px solid var(--line);border-radius:10px;box-shadow:0 10px 30px rgba(23,26,33,.14);animation:rise .16s var(--ease) both}
.mSelectList button{display:flex;align-items:center;justify-content:space-between;gap:8px;width:100%;padding:8px 10px;border:0;border-radius:7px;background:none;font:400 13px 'Noto Sans SC',sans-serif;color:var(--ink2);text-align:left;cursor:pointer;transition:background .12s}
.mSelectList button:hover{background:var(--gray)}
.mSelectList button.on{color:var(--blue);font-weight:600;background:#F5F7FF}
.mFoot{display:flex;align-items:center;gap:10px;margin-top:16px}
.mHint{font-size:11.5px;color:var(--faint)}
.mBtns{margin-left:auto;display:flex;gap:10px}
.mBtns button{padding:8px 20px;border-radius:8px;font:600 13px 'Noto Sans SC',sans-serif;cursor:pointer;transition:background .15s,border-color .15s}
.mBtns button:disabled{opacity:.45;cursor:not-allowed}
.btnGhost{border:1px solid var(--line);background:#fff;color:var(--ink2)}
.btnGhost:hover{background:var(--gray)}
.btnPri{border:1px solid var(--blue);background:var(--blue);color:#fff}
.btnPri:hover{background:#3D5BD9}
.filePick{position:absolute;width:1px;height:1px;opacity:0;pointer-events:none}
</style>
