import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { statuteDetail } from '@/data/mock'
import { store } from '@/store/app'
import { useNav } from '@/composables/useNav'

const route = useRoute()
const { openStatute, openJudgment, goHome } = useNav()

const detail = ref(null)
const notFound = ref(false)
const fav = ref(false)

/** 加载条文详情；未知 id 显示 404 态 */
function load(id){
  const d = statuteDetail(id)
  notFound.value = !d
  detail.value = d
  fav.value = d ? store.isFav(d.s.id) : false
  if(d) document.title = `${d.s.law}${d.s.art} · StatuteMind`
}

watch(() => route.params.id, id => { if(route.name === 'statute') load(id) }, { immediate: true })
watch(() => store.replay, r => { if(r?.type === 'statute') load(r.id) })

function toggleFav(){
  fav.value = store.toggleFav(detail.value.s.id)
}

const isExcerpt = computed(() => detail.value?.s.text.includes('节引'))
