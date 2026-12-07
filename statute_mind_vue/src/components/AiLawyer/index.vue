<template>
  <div class="ailaw" :class="{ on: open }">
    <!-- 对话面板 -->
    <transition name="pop">
      <section v-if="open" class="panel" role="dialog" aria-label="AI 小法对话">
        <header>
          <span class="ava" aria-hidden="true">法</span>
          <div class="tt">
            <b>AI 小法</b>
            <i>在线 · 演示问答</i>
          </div>
          <button class="x" aria-label="收起对话" @click="open = false">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><path d="M6 6l12 12M18 6 6 18"/></svg>
          </button>
        </header>

        <div ref="listEl" class="list">
          <div v-for="(m, i) in msgs" :key="i" class="row" :class="m.role">
            <div class="bubble">
              <p>{{ m.text }}</p>
              <div v-if="m.acts?.length" class="acts">
                <button v-for="a in m.acts" :key="a.label" @click="go(a.to)">{{ a.label }}</button>
              </div>
            </div>
          </div>
          <div v-if="typing" class="dots" aria-label="正在输入"><i /><i /><i /></div>
        </div>

        <div class="chips">
          <button v-for="c in chips" :key="c" :disabled="typing" @click="send(c)">{{ c }}</button>
        </div>

        <footer>
          <input
            v-model="draft" class="ask" placeholder="输入您的法律问题…"
            aria-label="输入您的法律问题" @keydown.enter="send()"
          >
          <button class="go" aria-label="发送" :disabled="typing || !draft.trim()" @click="send()">
            <svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M3.4 20.4 21 12 3.4 3.6 3.4 10l12.6 2-12.6 2z"/></svg>
          </button>
        </footer>
      </section>
    </transition>

    <!-- 悬浮球 -->
    <button class="fab" :aria-label="open ? '收起 AI 小法' : '打开 AI 小法'" :title="open ? '收起' : 'AI 小法'" @click="open = !open">
      <transition name="swap" mode="out-in">
        <svg v-if="!open" key="s" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
          <path d="M12 3v2.5M5.5 8.5 4 6.2M18.5 8.5 20 6.2"/>
          <path d="M12 5.5c-4.1 0-7 2.6-7 6 0 2 1 3.7 2.6 4.8L6.8 20l3.1-1.6c.7.1 1.4.2 2.1.2 4.1 0 7-2.6 7-6s-2.9-7.1-7-7.1Z"/>
          <path d="M9.2 10.4h.01M14.8 10.4h.01M9.5 13.4c1.5 1 3.5 1 5-.01"/>
        </svg>
        <svg v-else key="x" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6 6 18"/></svg>
      </transition>
    </button>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
