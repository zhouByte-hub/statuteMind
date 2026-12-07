<template>
  <transition name="up">
    <section v-if="open" class="runpanel" aria-label="运行追踪">
      <header>
        <b>运行追踪</b>
        <span v-if="ms" class="ms">耗时 {{ (ms / 1000).toFixed(2) }} s</span>
        <span class="demoTag">演示数据</span>
        <button class="close" aria-label="关闭运行面板" @click="$emit('close')">
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M5 5l14 14M19 5 5 19"/></svg>
        </button>
      </header>

      <div class="body">
        <!-- 运行输入 -->
        <div class="inputForm" :class="{ done: running || logs.length }">
          <h4>运行输入</h4>
          <div v-for="f in fields" :key="f.name" class="frow">
            <label :for="`wf-in-${f.name}`">{{ f.label || f.name }}</label>
            <textarea
              :id="`wf-in-${f.name}`" v-model="input[f.name]" rows="2"
              placeholder="如：公司拖欠工资 3 个月" :disabled="running"
            />
          </div>
          <div class="btns">
            <button v-if="!running" class="go" @click="$emit('run')">开始运行</button>
            <button v-else class="stop" @click="$emit('stop')">停止</button>
          </div>
          <p v-if="error" class="err" role="alert">{{ error }}</p>
        </div>

        <div class="logsWrap">
          <!-- 回复流式预览 -->
          <div v-if="answer || running" class="answer">
            <h4>回复</h4>
            <p>{{ answer }}<i v-if="running" class="caret" /></p>
          </div>

          <!-- 节点时序日志 -->
          <ol v-if="logs.length">
            <li v-for="l in logs" :key="l.id + l.status" :class="l.status">
              <button class="lrow" @click="toggle(l.id + l.status)">
                <i class="ldot" />
                <b>{{ l.label }}</b>
                <em v-if="l.status === 'failed'" class="lfail">{{ STATUS[l.status] }}</em>
                <em v-else>{{ STATUS[l.status] }}</em>
                <span class="lms">{{ l.ms }} ms</span>
                <svg class="chev" :class="{ open: expanded.has(l.id + l.status) }" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round"><path d="m6 9 6 6 6-6"/></svg>
              </button>
              <div v-if="expanded.has(l.id + l.status)" class="ldetail">
                <div><h5>输入</h5><pre>{{ pretty(l.input) }}</pre></div>
                <div><h5>输出</h5><pre>{{ pretty(l.output) }}</pre></div>
              </div>
            </li>
          </ol>
          <p v-else-if="!running" class="empty">点击「开始运行」后，这里将按执行顺序展示每个节点的输入与输出。</p>
        </div>
      </div>
    </section>
  </transition>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
