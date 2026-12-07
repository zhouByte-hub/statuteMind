/** 工作流连线：贝塞尔曲线，运行时激活的边带流光动画；选中时中点显示删除按钮 */
import { computed } from 'vue'
import { BaseEdge, EdgeLabelRenderer, getBezierPath } from '@vue-flow/core'

const props = defineProps({
  id: String,
  sourceX: Number,
  sourceY: Number,
  targetX: Number,
  targetY: Number,
  sourcePosition: String,
  targetPosition: String,
  markerEnd: String,
  data: Object,
  selected: Boolean
})

const emit = defineEmits(['remove'])

const p = computed(() => getBezierPath({
  sourceX: props.sourceX,
  sourceY: props.sourceY,
  targetX: props.targetX,
  targetY: props.targetY,
  sourcePosition: props.sourcePosition,
  targetPosition: props.targetPosition
}))
const path = computed(() => p.value[0])
const mid = computed(() => ({ x: p.value[1], y: p.value[2] }))
