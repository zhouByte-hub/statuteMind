import { computed, ref } from 'vue'
import { monitor } from '@/monitor/metrics'

/** 运行日历：按月展示每日任务热度，悬浮/聚焦查看当日完成率、失败率、文档解析与 RAG 指标 */
const WEEK = ['一', '二', '三', '四', '五', '六', '日']
const offset = ref(0) // 0 = 本月，负数 = 往前翻

const base = new Date(); base.setHours(0, 0, 0, 0)
const todayKey = `${base.getFullYear()}-${String(base.getMonth() + 1).padStart(2, '0')}-${String(base.getDate()).padStart(2, '0')}`

const title = computed(() => {
  const d = new Date(base.getFullYear(), base.getMonth() + offset.value, 1)
  return `${d.getFullYear()} 年 ${d.getMonth() + 1} 月`
})

/** 热度等级：按当日任务数分 5 档 */
const level = t => !t ? 0 : t < 6 ? 1 : t < 14 ? 2 : t < 24 ? 3 : 4

const cells = computed(() => {
  const first = new Date(base.getFullYear(), base.getMonth() + offset.value, 1)
  const y = first.getFullYear(), m = first.getMonth()
  const days = new Date(y, m + 1, 0).getDate()
  const arr = []
  for(let i = 0, lead = (first.getDay() + 6) % 7; i < lead; i++) arr.push(null)
  for(let d = 1; d <= days; d++){
    const key = `${y}-${String(m + 1).padStart(2, '0')}-${String(d).padStart(2, '0')}`
    const rec = monitor.days[key] || null
    arr.push({ d, m: m + 1, key, rec, today: key === todayKey, future: key > todayKey, level: level(rec?.t) })
  }
  return arr
})

/** 本月汇总（页脚） */
const summary = computed(() => {
  let t = 0, ok = 0
  for(const c of cells.value) if(c?.rec){ t += c.rec.t; ok += c.rec.ok }
  return t ? `本月 ${t} 个任务 · 完成率 ${Math.round(ok / t * 100)}%` : '本月暂无运行记录'
})

const pct = (a, b) => b ? `${Math.round(a / b * 100)}%` : '—'
const avgMs = r => r.t ? `${Math.round(r.ms / r.t / 100) / 10}s` : '—'
const avgHits = r => r.ragHit ? `${Math.round(r.ragScore / r.ragHit * 10) / 10} 条` : '—'
const fmtDate = c => `${c.m} 月 ${c.d} 日 · 周${'日一二三四五六'[new Date(c.key.replace(/-/g, '/')).getDay()]}`
