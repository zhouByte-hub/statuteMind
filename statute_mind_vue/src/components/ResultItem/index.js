import { computed } from 'vue'
import { highlight } from '@/utils/format'
import { useNav } from '@/composables/useNav'
import { store } from '@/store/app'

const props = defineProps({
  /** { s: 法条, mk: 命中关键词, score: 相关度 } */
  hit: { type: Object, required: true },
  index: { type: Number, default: 0 }
})
const { openStatute, openJudgment } = useNav()
const quoteHtml = computed(() => highlight(props.hit.s.text, props.hit.mk))
const fav = computed(() => store.isFav(props.hit.s.id))
