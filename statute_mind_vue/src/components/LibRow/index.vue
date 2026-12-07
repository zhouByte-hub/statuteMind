<template>
  <article ref="el" class="lrow" :style="{ '--i': index }">
    <div class="lt">
      <b>{{ s.law }}{{ s.art }}</b>
      <span class="subj">{{ s.subj }}</span>
      <span class="tag">{{ s.cat }}</span>
      <span v-if="s.tagNew" class="tag amber">新导入 · 演示</span>
    </div>
    <p class="q">{{ s.text }}</p>
    <div class="ract">
      <button v-if="s.jid" class="mini pri" @click="openJudgment(s.jid)">判相关行为</button>
      <button class="mini" @click="openSearch(s.subj)">去检索</button>
    </div>
  </article>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
