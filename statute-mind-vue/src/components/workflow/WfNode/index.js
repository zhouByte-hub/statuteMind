/** 工作流通用节点卡片：图标 + 名称 + 摘要 + 状态徽标 + 连接锚点（条件分支多输出） */
import { computed } from 'vue'
import { Handle, Position } from '@vue-flow/core'
import { NODE_TYPES, ELSE_HANDLE } from '@/workflow/registry'

const props = defineProps({
  id: { type: String, required: true },
  type: { type: String, required: true },
  data: { type: Object, required: true },
  selected: Boolean
})

const meta = computed(() => NODE_TYPES[props.type] || {})

const emit = defineEmits(['remove'])

const STATUS = {
  idle: null,
  running: { label: '运行中' },
  success: { label: '成功' },
  failed: { label: '失败' },
  skipped: { label: '跳过' }
}
const st = computed(() => STATUS[props.data.status] || null)

/** 直接回复卡片里的模板预览 */
const preview = computed(() => {
  const t = String(props.data.text || '').replace(/\s+/g, ' ').trim()
  return t.length > 46 ? t.slice(0, 46) + '…' : t
})
