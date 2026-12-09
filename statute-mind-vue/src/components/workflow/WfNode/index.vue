<template>
  <div class="wfnode" :class="{ sel: selected, [data.status || '']: !!data.status }">
    <Handle v-if="meta.hasTarget" type="target" :position="Position.Left" />

    <button class="del" aria-label="删除节点" title="删除节点" @click.stop="emit('remove')">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18" /></svg>
    </button>

    <header>
      <i class="ico" :style="{ color: meta.color, background: meta.color + '1A' }">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" v-html="meta.icon" />
      </i>
      <b class="name">{{ data.name || meta.label }}</b>
      <span v-if="st" class="st" :class="data.status">
        <i class="dot" />{{ st.label }}
      </span>
    </header>

    <p class="sum">{{ data.result || meta.summary(data) }}</p>

    <!-- 开始节点：列出输入字段 -->
    <ul v-if="type === 'start'" class="fields">
      <li v-for="f in data.fields || []" :key="f.name">
        <code>{{ f.name }}</code><span>{{ f.label }}</span>
      </li>
    </ul>

    <!-- 直接回复：模板预览 -->
    <p v-else-if="type === 'answer'" class="preview">{{ preview || '未配置回复内容' }}</p>

    <!-- LLM：模型行 -->
    <p v-else-if="type === 'llm'" class="preview">{{ data.model }}</p>

    <!-- 条件分支：每分支一个输出锚点 -->
    <template v-if="type === 'ifelse'">
      <div v-for="c in data.cases || []" :key="c.id" class="branch">
        <span class="blabel"><i class="bdot" />{{ c.label || '分支' }}<em v-if="c.keyword">含「{{ c.keyword }}」</em></span>
        <Handle type="source" :id="c.id" :position="Position.Right" />
      </div>
      <div class="branch else">
        <span class="blabel"><i class="bdot" />否则</span>
        <Handle type="source" :id="ELSE_HANDLE" :position="Position.Right" />
      </div>
    </template>

    <!-- 普通输出锚点（条件分支的输出在分支行内；开始节点也有输出） -->
    <Handle v-if="type !== 'ifelse' && meta.outputs !== 0" type="source" :position="Position.Right" />
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
