import { useRoute } from 'vue-router'
import BrandMark from '@/components/BrandMark/index.vue'

const route = useRoute()
const NAVS = [
  { name: 'search', label: '法条检索' },
  { name: 'judge', label: '行为判断' },
  { name: 'library', label: '知识库' },
  { name: 'workflow', label: '工作流' },
  { name: 'monitor', label: '运行监控' }
]
