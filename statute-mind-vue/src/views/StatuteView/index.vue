<template>
  <section class="sdet" aria-label="法条详情">

    <!-- 未知条文 -->
    <div v-if="notFound" class="missing">
      <h1>未找到该条文</h1>
      <p>链接指向的条文不在演示法条库中，可能已被移除或链接有误。</p>
      <button class="sm-btn pri" @click="goHome">返回检索</button>
    </div>

    <template v-else-if="detail">
      <!-- 顶部：面包屑 + 标题 + 标签 + 收藏 -->
      <header class="sm-head">
        <div class="sm-headIn">
          <nav class="crumb" aria-label="面包屑">
            <button class="linklike" @click="goHome">法条检索</button>
            <span class="sep">/</span>
            <b>条文详情</b>
          </nav>
          <div class="ttlRow">
            <h1 class="sm-title">{{ detail.s.law }}<span class="art">{{ detail.s.art }}</span></h1>
            <button class="star" :class="{ on: fav }" @click="toggleFav"
              :aria-label="fav ? '取消收藏该法条' : '收藏该法条'">
              <svg width="18" height="18" viewBox="0 0 24 24" :fill="fav ? '#E2A33C' : 'none'" aria-hidden="true">
                <path d="M12 2.6l2.9 5.9 6.5.95-4.7 4.6 1.1 6.5L12 17.5l-5.8 3.05 1.1-6.5-4.7-4.6 6.5-.95L12 2.6z" :stroke="fav ? '#E2A33C' : 'currentColor'" stroke-width="1.8" stroke-linejoin="round"/>
              </svg>
              <span>{{ fav ? '已收藏' : '收藏' }}</span>
            </button>
          </div>
          <div class="tags">
            <span class="tag cat">{{ detail.s.cat }}</span>
            <span class="tag" :class="detail.meta.status === '现行有效' ? 'ok' : 'warn'">{{ detail.meta.status }}</span>
            <span v-if="isExcerpt" class="tag exc">节引</span>
          </div>
        </div>
      </header>

      <div class="sbody">
        <div class="smain">
          <!-- 条文全文 -->
          <section class="blk">
            <h2>条文内容</h2>
            <blockquote class="lawText">{{ detail.s.text }}</blockquote>
            <p v-if="isExcerpt" class="excNote">* 本条为演示库节引，非完整条文；实际产品中将展示官方公布全文。</p>
          </section>

          <!-- 版本沿革 -->
          <section v-if="detail.meta.versions.length" class="blk">
            <h2>版本沿革<em>{{ detail.meta.versions.length }} 个版本 · 新在前</em></h2>
            <ol class="vline">
              <li v-for="(v, i) in detail.meta.versions" :key="i" :class="{ cur: i === 0 }">
                <i class="dot" aria-hidden="true"></i>
                <div class="vbody">
                  <b>{{ v.v }}</b><time class="num-tab">{{ v.date }}</time>
                  <p>{{ v.note }}</p>
                </div>
              </li>
            </ol>
          </section>

          <!-- 关联法条 -->
          <section v-if="detail.rel.length" class="blk">
            <h2>关联法条<em>{{ detail.rel.length }} 条 · 同部法律与关联行为</em></h2>
            <div class="relGrid">
              <button v-for="r in detail.rel" :key="r.id" class="relCard" @click="openStatute(r.id)">
                <b>{{ r.law }}{{ r.art }}</b>
                <span class="rsubj">{{ r.subj }} · {{ r.cat }}</span>
                <p>{{ r.text.length > 52 ? r.text.slice(0, 52) + '……' : r.text }}</p>
              </button>
            </div>
          </section>
        </div>

        <!-- 右侧：元信息 + 场景联动 -->
        <aside class="sside" aria-label="条文元信息">
          <div class="sm-card scard">
            <h3>条文元信息</h3>
            <dl class="metaList">
              <div><dt>制定机关</dt><dd>{{ detail.meta.org }}</dd></div>
              <div><dt>通过日期</dt><dd class="num-tab">{{ detail.meta.passed }}</dd></div>
              <div><dt>施行日期</dt><dd class="num-tab">{{ detail.meta.effect }}</dd></div>
              <div><dt>条文主旨</dt><dd>{{ detail.s.subj }}</dd></div>
            </dl>
          </div>

          <div v-if="detail.s.jid" class="sm-card scard">
            <h3>场景联动</h3>
            <p class="scap">该条文关联了可判断的行为场景，可一键生成推理图谱。</p>
            <button class="sm-btn pri full" @click="openJudgment(detail.s.jid)">用「行为判断」分析 →</button>
          </div>

          <p class="disclaimer">本页内容为演示数据，仅供参考，不构成法律意见。</p>
        </aside>
      </div>
    </template>
  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
