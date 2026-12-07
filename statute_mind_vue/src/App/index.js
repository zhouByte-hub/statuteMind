import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { NConfigProvider, NMessageProvider } from 'naive-ui'
import TopBar from '@/components/TopBar/index.vue'
import SiteFooter from '@/components/SiteFooter/index.vue'
import AiLawyer from '@/components/AiLawyer/index.vue'
import { prefersReduced } from '@/utils/env'

/* Naive UI 主题：对齐站点设计变量（主色 / 字体 / 圆角） */
const themeOverrides = {
  common: {
    primaryColor: '#3D5CE5',
    primaryColorHover: '#5A73EA',
    primaryColorPressed: '#2F49CE',
    primaryColorSuppl: '#3D5CE5',
    borderRadius: '8px',
    borderRadiusSmall: '6px',
    fontFamily: "'Noto Sans SC', -apple-system, 'PingFang SC', sans-serif"
  }
}

/** 顶部导航顺序：向右切换新页从右滑入，向左切换从左滑入（PPT 式） */
const ORDER = ['search', 'judge', 'library', 'workflow', 'workflow-edit', 'monitor']
const idx = n => (n === 'workflow-edit' ? 3 : n === 'statute' ? 0 : ORDER.indexOf(n))

const route = useRoute()
const tname = ref('')
watch(() => route.name, (n, o) => {
  const a = idx(n), b = idx(o)
  if(a < 0 || b < 0 || a === b || prefersReduced){ tname.value = ''; return }
  tname.value = a > b ? 'slide-next' : 'slide-prev'
})
