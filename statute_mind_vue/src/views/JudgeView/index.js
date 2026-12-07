import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ChipsRow from '@/components/ChipsRow/index.vue'
import NoticeBox from '@/components/NoticeBox/index.vue'
import AnalysisGraph from '@/components/graph/AnalysisGraph/index.vue'
import GraphDetail from '@/components/graph/GraphDetail/index.vue'
import { store } from '@/store/app'
import { useNav } from '@/composables/useNav'
import { JUDGMENTS, PRESET_KEYS, JUDGE_EXAMPLES } from '@/data/mock'
import { buildNodes } from '@/utils/graph'
import { prefersReduced } from '@/utils/env'
import { beginTask } from '@/monitor/metrics'

const route = useRoute()
const router = useRouter()
const { openJudgment } = useNav()

const inputEl = ref(null)
const desc = ref('')
const current = ref(null)   // 命中的判断对象
const notFound = ref('')    // 未收录时的行为描述
const selected = ref('def')

const hasResult = computed(() => !!(current.value || notFound.value))
const headName = computed(() => (current.value ? current.value.name : notFound.value))
const detailNode = computed(() => current.value && buildNodes(current.value)[selected.value])

const scrollTop = () => window.scrollTo({ top: 0, behavior: prefersReduced ? 'auto' : 'smooth' })

function runJudgment(jid){
  const J = JUDGMENTS[jid]
  if(!J) return
  const end = beginTask('judge', J.name)
  current.value = J
  notFound.value = ''
  desc.value = J.name
  selected.value = 'def'
  end('success', '推理图谱已生成')
  scrollTop()
}

function submit(){
  const q = desc.value.trim()
  if(!q){ inputEl.value?.focus(); return }
  const hit = PRESET_KEYS.find(([re]) => new RegExp(re).test(q))
  if(hit){
    route.query.j === hit[1] ? runJudgment(hit[1]) : router.push({ name: 'judge', query: { j: hit[1] } })
    return
  }
  // 未收录：记一次失败任务，供监控错误率统计
  const end = beginTask('judge', `「${q}」`)
  current.value = null
  notFound.value = q
  end('failed', '行为未收录')
  scrollTop()
}

async function reset(){
  current.value = null
  notFound.value = ''
  desc.value = ''
  if(route.query.j) await router.replace({ name: 'judge' })
  inputEl.value?.focus()
}

/** 路由 ?j= 是判断的唯一事实源；清除参数即回到空态 */
watch(() => route.query.j, j => {
  if(j && JUDGMENTS[j]) runJudgment(j)
  else if(!j){ current.value = null; notFound.value = '' }
}, { immediate: true })

watch(() => store.replay, r => { if(r?.type === 'judge') runJudgment(r.id) })
