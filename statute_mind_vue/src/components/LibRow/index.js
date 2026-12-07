import { ref, watch } from 'vue'
import { useNav } from '@/composables/useNav'
import { prefersReduced } from '@/utils/env'

const props = defineProps({
  s: { type: Object, required: true },
  index: { type: Number, default: 0 },
  /** 每次递增触发一次「定位 + 蓝底高亮」 */
  flashSeq: { type: Number, default: 0 }
})
const { openSearch, openJudgment } = useNav()
const el = ref(null)

watch(() => props.flashSeq, () => {
  const node = el.value
  if(!node) return
  // 同步移除再立即加回（不经历绘制），保证 flashbg 动画可重复触发且不重放入场动画
  node.classList.remove('flash')
  void node.offsetWidth
  node.classList.add('flash')
  node.scrollIntoView({ block: 'center', behavior: prefersReduced ? 'auto' : 'smooth' })
})
