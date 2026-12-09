/** 指标数值卡片。status: ok|warn（超阈值红色高亮）；tag: 右上角补充说明（如阈值） */
defineProps({
  label: { type: String, required: true },
  value: { type: [Number, String], default: '—' },
  unit: { type: String, default: '' },
  sub: { type: String, default: '' },
  tag: { type: String, default: '' },
  status: { type: String, default: 'ok' }
})
