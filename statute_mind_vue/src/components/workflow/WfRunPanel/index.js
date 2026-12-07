/** 底部运行追踪面板：运行输入 → 执行 → 节点日志（输入/输出 JSON 可展开）+ 回复流式预览 */
import { reactive } from 'vue'

defineProps({
  open: Boolean,
  running: Boolean,
  error: { type: String, default: '' },
  ms: { type: Number, default: 0 },
  answer: { type: String, default: '' },
  /** 开始节点字段定义 [{ name, label }] */
  fields: { type: Array, default: () => [] },
  /** 运行输入（响应式对象，直接双向写） */
  input: { type: Object, required: true },
  /** 节点执行日志 [{ id,label,type,status,ms,input,output }] */
  logs: { type: Array, default: () => [] }
})
const emit = defineEmits(['close', 'run', 'stop'])

const expanded = reactive(new Set())
function toggle(id){
  expanded.has(id) ? expanded.delete(id) : expanded.add(id)
}
const pretty = v => JSON.stringify(v, null, 2)

const STATUS = { success: '成功', failed: '失败', skipped: '跳过' }
