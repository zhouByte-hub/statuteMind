<template>
  <div class="cal">
    <header class="chead">
      <button class="nav" :disabled="offset <= -3" aria-label="上一月" @click="offset--">
        <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" aria-hidden="true"><path d="M15 5l-7 7 7 7"/></svg>
      </button>
      <span class="mtitle">{{ title }}</span>
      <button class="nav" :disabled="offset >= 0" aria-label="下一月" @click="offset++">
        <svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" aria-hidden="true"><path d="M9 5l7 7-7 7"/></svg>
      </button>
    </header>

    <div class="grid" role="grid" aria-label="按日运行热力">
      <span v-for="w in WEEK" :key="w" class="wd">{{ w }}</span>
      <template v-for="(c, i) in cells" :key="c?.key ?? `b${i}`">
        <span v-if="!c" class="cell blank" />
        <span
          v-else
          class="cell day"
          :class="[`lv${c.level}`, { today: c.today, future: c.future, 'edge-l': i % 7 < 2, 'edge-r': i % 7 > 4 }]"
          :tabindex="c.rec ? 0 : -1"
        >
          <i class="num-tab">{{ c.d }}</i>
          <span v-if="c.rec" class="tip" role="tooltip">
            <b>{{ fmtDate(c) }}<em v-if="c.rec.demo">演示数据</em></b>
            <span class="row">任务完成率 <em>{{ pct(c.rec.ok, c.rec.t) }}</em><small>{{ c.rec.t }} 个任务</small></span>
            <span class="row">任务失败率 <em>{{ pct(c.rec.fail, c.rec.t) }}</em><small>跳过 {{ c.rec.skip }}</small></span>
            <span class="row">文档解析成功率 <em>{{ c.rec.imp ? pct(c.rec.impOk, c.rec.imp) : '—' }}</em><small>{{ c.rec.imp }} 次导入</small></span>
            <span class="row">RAG 检索 <em>{{ c.rec.rag }} 次</em><small>命中率 {{ pct(c.rec.ragHit, c.rec.rag) }}</small></span>
            <span class="row">平均命中 <em>{{ avgHits(c.rec) }}</em><small>共 {{ c.rec.ragScore }} 条</small></span>
            <span class="row">平均任务耗时 <em>{{ avgMs(c.rec) }}</em><small>LLM 调用 {{ c.rec.llm }} 次</small></span>
          </span>
          <span v-else-if="!c.future" class="tip"><b>{{ fmtDate(c) }}</b><span class="none">当日无运行记录</span></span>
        </span>
      </template>
    </div>

    <footer class="cfoot">
      <span class="legend">少 <i class="lv0" /><i class="lv1" /><i class="lv2" /><i class="lv3" /><i class="lv4" /> 多</span>
      <span class="sum">{{ summary }}</span>
    </footer>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
