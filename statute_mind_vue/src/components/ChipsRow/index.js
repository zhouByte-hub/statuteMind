defineProps({
  label: { type: String, default: '' },
  /** [{ value, label, count?, active? }] */
  items: { type: Array, required: true },
  align: { type: String, default: 'center' }
})
defineEmits(['select'])
