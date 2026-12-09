/** AI 小法：全局法律咨询对话助手。默认悬浮球，点击展开对话面板（纯前端演示问答）。 */
import { ref, reactive, nextTick, watch } from 'vue'
import { useRouter } from 'vue-router'
import { beginTask } from '@/monitor/metrics'

const router = useRouter()
const open = ref(false)
const typing = ref(false)
const draft = ref('')
const listEl = ref(null)
/** 消息：{ role: 'ai' | 'user', text, acts?: [{ label, to }] } */
const msgs = reactive([
  { role: 'ai', text: '您好，我是 AI 小法 🧑‍⚖️ 有法律问题可以随时问我，也可以帮您跳转到对应的分析工具。' }
])

/** 建议问题（点击即发送） */
const chips = ['拖欠工资怎么办', '高空抛物违法吗', '租房押金不退']

/** 演示问答规则：关键词 → 回复 + 快捷跳转 */
const RULES = [
  {
    kws: ['工资', '欠薪', '拖欠', '劳动报酬', '劳动'],
    text: '您咨询的是劳动报酬类问题。根据《劳动合同法》第三十条，用人单位应当按照约定及时足额支付劳动报酬；拖欠的，劳动者可依法向法院申请支付令。依据第八十五条，逾期不支付的还可按应付金额 50%–100% 加付赔偿金。建议保留工资条、考勤记录等证据，仲裁时效为一年，也可拨打 12333 求助。',
    acts: [
      { label: '查看行为判断', to: { name: 'judge', query: { j: 'j1' } } },
      { label: '检索相关法条', to: { name: 'search', query: { q: '拖欠工资' } } }
    ]
  },
  {
    kws: ['骂', '辱', '诽谤', '网暴', '名誉'],
    text: '在网上辱骂他人可能构成公然侮辱、诽谤。依据《治安管理处罚法》第四十二条，可处五日以下拘留或五百元以下罚款，情节较重的处五至十日拘留；《民法典》第一千零二十四条同时保护名誉权，可主张停止侵害、赔礼道歉与赔偿。点击/浏览达 5,000 次或转发 500 次以上还可能构成诽谤罪，建议立即删除内容并保存截图证据。',
    acts: [
      { label: '查看行为判断', to: { name: 'judge', query: { j: 'j2' } } },
      { label: '检索相关法条', to: { name: 'search', query: { q: '网上辱骂' } } }
    ]
  },
  {
    kws: ['高空', '抛物', '坠物'],
    text: '高空抛物是法律明文禁止的行为。《民法典》第一千二百五十四条规定禁止从建筑物中抛掷物品，造成损害的由侵权人依法承担赔偿责任；难以确定具体侵权人的，由可能加害的建筑物使用人补偿。《刑法》第二百九十一条之二进一步规定，情节严重的可处一年以下有期徒刑、拘役或者管制。抛掷行为本身即违法，无须等到造成损害。',
    acts: [
      { label: '查看行为判断', to: { name: 'judge', query: { j: 'j3' } } },
      { label: '检索相关法条', to: { name: 'search', query: { q: '高空抛物' } } }
    ]
  },
  {
    kws: ['狗', '犬', '宠物', '咬'],
    text: '饲养动物致人损害适用无过错责任。《民法典》第一千二百四十五条规定，饲养的动物造成他人损害的，饲养人或管理人应当承担侵权责任，但能证明损害因被侵权人故意或重大过失造成的可以不承担或减轻责任。《治安管理处罚法》第七十五条规定，放任动物恐吓他人的可处二百元以上五百元以下罚款。',
    acts: [{ label: '检索相关法条', to: { name: 'search', query: { q: '狗咬人' } } }]
  },
  {
    kws: ['噪音', '噪声', '扰民', '广场舞'],
    text: '制造噪声干扰他人正常生活的，依据《治安管理处罚法》第五十八条，处警告；警告后不改正的，处二百元以上五百元以下罚款。可以先与对方沟通、请物业协调，或拨打 110、12345 反映。',
    acts: [{ label: '检索相关法条', to: { name: 'search', query: { q: '噪音扰民' } } }]
  },
  {
    kws: ['租房', '押金', '租金', '租赁', '租'],
    text: '租赁相关权益受《民法典》合同编保护：第七百零三条界定租赁合同，第七百二十一条规定承租人应按约定期限支付租金。押金返还、扣减规则以合同约定为准，房东无正当理由拒退押金的，可协商、投诉或起诉维权，注意保留合同、付款凭证与沟通记录。',
    acts: [{ label: '检索相关法条', to: { name: 'search', query: { q: '租房押金' } } }]
  },
  {
    kws: ['工作流', '流程'],
    text: '工作流编排可以把「问题分类 → 知识检索 → 条件分支 → 生成回复」等步骤串成自动化流程，支持可视化拖拽与一键试运行。要不要去看看内置的「欠薪维权助手」示例？',
    acts: [{ label: '打开工作流', to: { name: 'workflow' } }]
  },
  {
    kws: ['你好', '您好', '在吗', 'hi', 'hello', '介绍'],
    text: '您好！我是 AI 小法，可以为您：解答常见法律问题、指引使用「法条检索 / 行为判断 / 知识库 / 工作流」工具。您可以试试下面的快捷问题。'
  }
]

const FALLBACK = '抱歉，演示版暂只内置了常见法律问题的解答。您可以问我：拖欠工资、网上辱骂、高空抛物、噪音扰民、租房押金等，或直接使用顶部导航的工具。'

function reply(q){
  const t = q.toLowerCase()
  return RULES.find(r => r.kws.some(k => t.includes(k)))
}

function push(m){
  msgs.push(m)
  nextTick(() => { if(listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight })
}

function send(text){
  const q = (text ?? draft.value).trim()
  if(!q || typing.value) return
  const end = beginTask('chat', q.length > 12 ? q.slice(0, 12) + '…' : q)
  draft.value = ''
  push({ role: 'user', text: q })
  typing.value = true
  const rule = reply(q)
  const full = rule ? rule.text : FALLBACK
  const acts = rule?.acts
  // 打字机效果：逐字呈现
  const echo = { role: 'ai', text: '' }
  push(echo)
  let i = 0
  const tick = () => {
    i = Math.min(full.length, i + 2)
    echo.text = full.slice(0, i)
    if(listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight
    if(i < full.length){ setTimeout(tick, 16) }
    else{
      if(acts) echo.acts = acts
      typing.value = false
      end(rule ? 'success' : 'failed', rule ? '命中知识条目' : '未命中，已回退兜底话术')
    }
  }
  setTimeout(tick, 260)
}

function go(to){
  router.push(to)
  open.value = false
}

watch(open, v => {
  if(v) nextTick(() => { if(listEl.value) listEl.value.scrollTop = listEl.value.scrollHeight })
})
