/** 左侧节点库：按分组列出节点类型，支持拖拽入画布 / 点击添加 */
import { NODE_GROUPS, NODE_TYPES } from '@/workflow/registry'

defineEmits(['add'])

function onDragStart(e, type){
  e.dataTransfer.setData('application/wf-type', type)
  e.dataTransfer.effectAllowed = 'copy'
}
