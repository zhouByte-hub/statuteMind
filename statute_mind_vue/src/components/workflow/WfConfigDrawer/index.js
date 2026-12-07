/**
 * 右侧配置抽屉：节点改名 + 按 type 的专属表单 + 上游变量引用（点击复制）。
 * 直接修改选中节点的 data（响应式对象），关闭即生效。
 */
import { computed, ref } from 'vue'
import { NODE_TYPES } from '@/workflow/registry'

const props = defineProps({
  /** 选中的画布节点（响应式对象） */
  node: { type: Object, required: true },
  /** 上游变量：[{ nodeId, nodeLabel, varName, varLabel }] */
  upstream: { type: Array, default: () => [] }
})
const emit = defineEmits(['close', 'remove'])

const meta = computed(() => NODE_TYPES[props.node.type] || {})
const d = computed(() => props.node.data)

const copied = ref('')
async function copyRef(u){
  const ref = `{{#${u.nodeId}.${u.varName}#}}`
  try{ await navigator.clipboard.writeText(ref) }catch{
    const ta = document.createElement('textarea')
    ta.value = ref
    document.body.appendChild(ta)
    ta.select()
    document.execCommand('copy')
    ta.remove()
  }
  copied.value = ref
  setTimeout(() => { if(copied.value === ref) copied.value = '' }, 1600)
}

function addField(){ d.value.fields.push({ name: `field_${d.value.fields.length + 1}`, label: '新字段' }) }
function addClass(){ d.value.classes.push('新分类') }
function addCase(){
  d.value.cases.push({ id: `c${Date.now().toString(36)}`, label: `分支 ${d.value.cases.length + 1}`, keyword: '' })
}
function addRef(){ d.value.refs.push('{{#') }
