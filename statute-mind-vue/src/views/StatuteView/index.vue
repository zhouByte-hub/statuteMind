<template>
  <section class="sdet" aria-label="法条详情">
    <!-- 面包屑 -->
    <nav class="crumb" aria-label="面包屑">
      <button class="linklike" @click="goHome">法条检索</button>
      <span class="sep">/</span>
      <b>条文详情</b>
    </nav>

    <!-- 未知条文 -->
    <div v-if="notFound" class="missing">
      <h1>未找到该条文</h1>
      <p>链接指向的条文不在演示法条库中，可能已被移除或链接有误。</p>
      <button class="goSearch" @click="goHome">返回检索</button>
    </div>

    <template v-else-if="detail">
      <!-- 标题区 -->
      <header class="dhead">
        <div class="ttlRow">
          <h1>{{ detail.s.law }}<span class="art">{{ detail.s.art }}</span></h1>
          <button class="star" :class="{ on: fav }" @click="toggleFav"
            :aria-label="fav ? '取消收藏该法条' : '收藏该法条'">
            <svg width="20" height="20" viewBox="0 0 24 24" :fill="fav ? '#E8A23F' : 'none'" aria-hidden="true">
              <path d="M12 2.6l2.9 5.9 6.5.95-4.7 4.6 1.1 6.5L12 17.5l-5.8 3.05 1.1-6.5-4.7-4.6 6.5-.95L12 2.6z" :stroke="fav ? '#E8A23F' : '#8A93A3'" stroke-width="1.8" stroke-linejoin="round"/>
            </svg>
            <span>{{ fav ? '已收藏' : '收藏' }}</span>
          </button>
        </div>
        <div class="tags">
          <span class="tag cat">{{ detail.s.cat }}</span>
          <span class="tag" :class="detail.meta.status === '现行有效' ? 'ok' : 'warn'">{{ detail.meta.status }}</span>
          <span v-if="isExcerpt" class="tag exc">节引</span>
        </div>
      </header>

      <!-- 元信息 -->
      <div class="metaCard" role="table" aria-label="条文元信息">
        <div class="mrow"><span class="k">制定机关</span><b>{{ detail.meta.org }}</b></div>
        <div class="mrow"><span class="k">通过日期</span><b class="num-tab">{{ detail.meta.passed }}</b></div>
        <div class="mrow"><span class="k">施行日期</span><b class="num-tab">{{ detail.meta.effect }}</b></div>
        <div class="mrow"><span class="k">条文主旨</span><b>{{ detail.s.subj }}</b></div>
      </div>

      <!-- 条文全文 -->
      <div class="blk">
        <h2>条文内容</h2>
        <blockquote class="lawText">{{ detail.s.text }}</blockquote>
        <p v-if="isExcerpt" class="excNote">* 本条为演示库节引，非完整条文；实际产品中将展示官方公布全文。</p>
      </div>

      <!-- 版本沿革 -->
      <div v-if="detail.meta.versions.length" class="blk">
        <h2>版本沿革</h2>
        <ol class="vline">
          <li v-for="(v, i) in detail.meta.versions" :key="i" :class="{ cur: i === 0 }">
            <i class="dot" aria-hidden="true"></i>
            <div class="vbody">
              <b>{{ v.v }}</b><time class="num-tab">{{ v.date }}</time>
              <p>{{ v.note }}</p>
            </div>
          </li>
        </ol>
      </div>

      <!-- 关联法条 -->
      <div v-if="detail.rel.length" class="blk">
        <h2>关联法条 <em>{{ detail.rel.length }} 条 · 同部法律与关联行为</em></h2>
        <div class="relGrid">
          <button v-for="r in detail.rel" :key="r.id" class="relCard" @click="openStatute(r.id)">
            <b>{{ r.law }}{{ r.art }}</b>
            <span class="rsubj">{{ r.subj }} · {{ r.cat }}</span>
            <p>{{ r.text.length > 52 ? r.text.slice(0, 52) + '……' : r.text }}</p>
          </button>
        </div>
      </div>

      <!-- 行为入口 -->
      <div v-if="detail.s.jid" class="blk">
        <h2>场景联动</h2>
        <div class="linkRow">
          <button class="goJudge" @click="openJudgment(detail.s.jid)">用「行为判断」分析相关行为 →</button>
        </div>
      </div>

      <p class="disclaimer">本页内容为演示数据，仅供参考，不构成法律意见。</p>
    </template>
  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
