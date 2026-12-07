import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ChipsRow from '@/components/ChipsRow/index.vue'
import NoticeBox from '@/components/NoticeBox/index.vue'
import ResultItem from '@/components/ResultItem/index.vue'
import { store } from '@/store/app'
import { useNav } from '@/composables/useNav'
import { STATUTES, SEARCH_EXAMPLES, SEARCH_SUGGESTIONS, statuteDetail } from '@/data/mock'
import { prefersReduced } from '@/utils/env'
import { beginTask } from '@/monitor/metrics'

const route = useRoute()
const router = useRouter()
const { openSearch, openStatute } = useNav()

const inputEl = ref(null)
const input = ref('')
const searching = ref(false)
const elapsed = ref(0)
const results = ref([])
const emptyQ = ref('')
const runSeq = ref(0) // 递增序号：让同批结果的入场动画可重放

const exampleItems = SEARCH_EXAMPLES.map(k => ({ value: k, label: k }))
const suggestionItems = SEARCH_SUGGESTIONS.map(k => ({ value: k, label: k }))

/** 收藏条目 → { id, title, subj } */
const favItems = computed(() => store.favs
  .map(id => statuteDetail(id)?.s)
  .filter(Boolean)
  .map(s => ({ id: s.id, title: `${s.law}${s.art}`, subj: s.subj })))

const fmtTime = at => new Date(at).toLocaleDateString('zh-CN', { month: 'numeric', day: 'numeric' })

let timer = null
let endPrev = null // 被新检索取代的任务，结束时标记 skipped

/** 演示检索：关键词 × 内置法条关键词表做双向包含匹配并计分 */
function runSearch(q){
  q = (q || '').trim()
  if(!q){ inputEl.value?.focus(); return }
  clearTimeout(timer)
  if(endPrev) endPrev('skipped', '被新检索取代')
  const end = beginTask('search', `「${q}」`)
  endPrev = end
  input.value = q
  store.addHistory(q)
  searching.value = true
  results.value = []
  emptyQ.value = ''
  elapsed.value = (q.length * 37 % 280 + 140) / 1000
  runSeq.value++
  const hits = STATUTES
    .map(s => {
      const mk = s.kws.filter(k => q.includes(k) || k.includes(q))
      return mk.length
        ? { s, mk, score: Math.min(97, 84 + 6 * Math.min(mk.length, 2) + (q.includes(s.subj.slice(0, 2)) ? 4 : 0)) }
        : null
    })
    .filter(Boolean)
    .sort((a, b) => b.score - a.score)
  clearTimeout(timer)
  timer = setTimeout(() => {
    searching.value = false
    if(hits.length) results.value = hits
    else emptyQ.value = q
    end(hits.length ? 'success' : 'failed', hits.length ? `${hits.length} 条命中` : '未命中')
    endPrev = null
  }, prefersReduced ? 0 : 700)
}

function submit(){
  const q = input.value.trim()
  if(!q){ inputEl.value?.focus(); return }
  // 同词重查时路由不变，直接重放
  route.query.q === q ? runSearch(q) : router.push({ name: 'search', query: { q } })
}

async function resetSearch(){
  await router.replace({ name: 'search' })
  input.value = ''
  window.scrollTo({ top: 0, behavior: prefersReduced ? 'auto' : 'smooth' })
  inputEl.value?.focus()
}

/** 快捷清除：有检索结果时回到首页形态，否则仅清空输入框 */
function clearInput(){
  route.query.q ? resetSearch() : (input.value = '', inputEl.value?.focus())
}

/* ===== 语音输入：长按麦克风说话，识别文字实时绑定到输入框（Web Speech API） ===== */
const SR = window.SpeechRecognition || window.webkitSpeechRecognition
const micOn = ref(false) // 正在录音
const micTip = ref('')
let recog = null
let holding = false // 是否仍按住
let baseText = ''   // 按下时的输入框内容，识别文字追加在其后
let tipTimer = null

function showTip(msg){
  micTip.value = msg
  clearTimeout(tipTimer)
  tipTimer = setTimeout(() => { micTip.value = '' }, 2600)
}

function micStart(){
  if(!SR){ showTip('当前浏览器不支持语音识别，请使用 Chrome / Edge'); return }
  if(micOn.value) return
  holding = true
  const r = new SR()
  recog = r
  r.lang = 'zh-CN'
  r.interimResults = true // 中间结果也实时上屏
  r.maxAlternatives = 1
  baseText = input.value
  r.onresult = e => {
    let final = '', interim = ''
    for(let i = 0; i < e.results.length; i++){
      const res = e.results[i]
      res.isFinal ? final += res[0].transcript : interim += res[0].transcript
    }
    input.value = baseText + final + interim
  }
  r.onerror = e => {
    if(e.error === 'not-allowed' || e.error === 'service-not-allowed') showTip('麦克风权限被拒绝，请在浏览器地址栏允许使用麦克风')
    else if(e.error === 'no-speech') showTip('未检测到语音，请按住麦克风后说话')
  }
  r.onend = () => { if(holding){ try{ r.start() }catch{ /* 已释放 */ } } } // 静音自动断流时，按住期间续录
  try{ r.start() }catch{ return }
  micOn.value = true
}

function micStop(){
  holding = false
  if(recog){ try{ recog.stop() }catch{ /* 已停止 */ } recog = null }
  micOn.value = false
  inputEl.value?.focus()
}

onBeforeUnmount(() => { micStop(); clearTimeout(tipTimer) })

/** 路由 ?q= 是检索的唯一事实源（深链 / 返回 / 重放共用） */
watch(() => route.query.q, q => {
  if(q) runSearch(q)
  else {
    clearTimeout(timer)
    searching.value = false
    results.value = []
    emptyQ.value = ''
  }
}, { immediate: true })

watch(() => store.replay, r => { if(r?.type === 'search') runSearch(r.id) })
