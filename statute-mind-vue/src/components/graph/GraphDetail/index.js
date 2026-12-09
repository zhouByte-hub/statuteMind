import { useNav } from '@/composables/useNav'

defineProps({
  /** buildNodes 产出的图谱节点 */
  node: { type: Object, required: true }
})
const { openLibrary, openSearch } = useNav()
