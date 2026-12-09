<template>
  <section class="vsearch" :class="{ compact: !!route.query.q }" aria-label="法条检索">
    <div class="heroWrap">
      <h1 class="tagline">把生活语言翻译成法律语言 · 条文出处可查</h1>
      <div class="sboxRow">
        <div class="sbox">
          <input
            ref="inputEl" v-model="input" type="text"
            placeholder="输入关键词，如：拖欠工资" aria-label="法条关键词"
            @keydown.enter="submit"
          >
          <button v-if="input" class="clr" aria-label="清空输入" title="清空" @click="clearInput">×</button>
          <button
            class="mic" :class="{ on: micOn }"
            :title="micOn ? '松开结束语音输入' : '长按说话'"
            :aria-label="micOn ? '松开结束语音输入' : '长按开始语音输入'"
            @mousedown.prevent="micStart" @mouseup="micStop" @mouseleave="micOn && micStop()"
            @touchstart.prevent="micStart" @touchend.prevent="micStop" @touchcancel="micStop"
            @keydown.enter.space.prevent="micOn ? micStop() : micStart()" @keyup.enter.space="micStop"
          >
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="9" y="3" width="6" height="11" rx="3"/><path d="M5 11a7 7 0 0 0 14 0M12 18v3"/></svg>
          </button>
          <button class="go" @click="submit">搜法条</button>
        </div>
      </div>
      <p v-if="micTip" class="mictip" role="status">{{ micTip }}</p>
      <ChipsRow label="示例：" :items="exampleItems" @select="it => openSearch(it.value)" />
      <div class="panels">
        <!-- 检索历史（持久化） -->
        <div class="panel">
          <h2>检索历史
            <button v-if="store.history.length" class="linklike danger" @click="store.clearHistory()">清空</button>
          </h2>
          <template v-if="store.history.length">
            <div v-for="h in store.history.slice(0, 6)" :key="h.q" class="hrow">
              <button class="hmain" @click="openSearch(h.q)">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="12" cy="12" r="9" stroke="#5F6672" stroke-width="2"/><path d="M12 7v5l3 2" stroke="#5F6672" stroke-width="2" stroke-linecap="round"/></svg>
                <b>{{ h.q }}</b>
              </button>
              <time class="num-tab">{{ fmtTime(h.at) }}</time>
              <button class="del" aria-label="删除该条历史" @click="store.removeHistory(h.q)">×</button>
            </div>
          </template>
          <p v-else class="none">暂无检索记录，试试上方示例关键词</p>
        </div>
        <!-- 我的收藏 -->
        <div class="panel">
          <h2>我的收藏</h2>
          <template v-if="favItems.length">
            <button v-for="f in favItems" :key="f.id" class="frow" @click="openStatute(f.id)">
              <svg width="14" height="14" viewBox="0 0 24 24" fill="#E8A23F" aria-hidden="true"><path d="M12 2.6l2.9 5.9 6.5.95-4.7 4.6 1.1 6.5L12 17.5l-5.8 3.05 1.1-6.5-4.7-4.6 6.5-.95L12 2.6z"/></svg>
              <b>{{ f.title }}</b><em>{{ f.subj }}</em>
            </button>
          </template>
          <p v-else class="none">检索后点击条目右侧 ☆ 即可收藏法条</p>
        </div>
      </div>
    </div>

    <div class="loadbar" v-show="searching" aria-hidden="true"><i></i></div>

    <div class="serp">
      <p class="meta" role="status">
        <template v-if="searching">关键词「{{ input }}」 · 正在检索演示法条库…</template>
        <template v-else-if="emptyQ">
          关键词「{{ emptyQ }}」 · 演示数据
          <button class="linklike" @click="resetSearch">重新输入</button>
        </template>
        <template v-else-if="results.length">关键词「{{ input }}」 · 命中 {{ results.length }} 条 · 演示检索 {{ elapsed.toFixed(2) }} s · 演示数据</template>
      </p>
      <NoticeBox
        v-if="emptyQ"
        :title="`演示库未收录「${emptyQ}」`"
        text="原型只内置部分常见场景法条。换个更具体的关键词，或试试："
      >
        <ChipsRow :items="suggestionItems" @select="it => openSearch(it.value)" />
      </NoticeBox>
      <ResultItem v-for="h in results" :key="`${runSeq}-${h.s.id}`" :hit="h" :index="results.indexOf(h)" />
    </div>
  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
