<template>
  <article class="r" :style="{ '--i': index }">
    <h3>
      <button class="rtitle" :aria-label="`查看 ${hit.s.law}${hit.s.art} 条文详情`" @click="openStatute(hit.s.id)">
        {{ hit.s.law }}{{ hit.s.art }}<span class="rsubj">（{{ hit.s.subj }}）</span>
      </button>
      <button class="star" :class="{ on: fav }" :aria-label="fav ? '取消收藏' : '收藏该法条'"
        :title="fav ? '取消收藏' : '收藏'" @click="store.toggleFav(hit.s.id)">
        <svg width="16" height="16" viewBox="0 0 24 24" :fill="fav ? '#E8A23F' : 'none'" aria-hidden="true">
          <path d="M12 2.6l2.9 5.9 6.5.95-4.7 4.6 1.1 6.5L12 17.5l-5.8 3.05 1.1-6.5-4.7-4.6 6.5-.95L12 2.6z" :stroke="fav ? '#E8A23F' : '#8A93A3'" stroke-width="1.8" stroke-linejoin="round"/>
        </svg>
      </button>
    </h3>
    <div class="rsrc">
      <span class="tag">{{ hit.s.cat }}</span>
      <span>演示法条库 · 精选节引</span>
      <span class="rscore num-tab">相关度 {{ hit.score }}%</span>
    </div>
    <!-- 条文摘引：highlight 内部已转义，受控 HTML -->
    <p class="rquote" v-html="quoteHtml"></p>
    <div class="ract">
      <button v-if="hit.s.jid" class="mini pri" @click="openJudgment(hit.s.jid)">判相关行为</button>
      <button class="mini" @click="openStatute(hit.s.id)">查看条文详情</button>
    </div>
  </article>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
