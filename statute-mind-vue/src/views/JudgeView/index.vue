<template>
  <section class="vjudge" aria-label="行为判断">
    <div class="judgeWrap">
      <!-- 左：行为输入面板 -->
      <aside class="jleft" aria-label="行为输入面板">
        <h1 class="jleftTitle">行为判断</h1>
        <p class="jleftSub">描述一个行为，即刻生成「行为 → 定性 → 法条 → 处罚 → 风险」分析图谱</p>
        <label class="fieldLabel" for="judgeInput">行为描述</label>
        <textarea
          id="judgeInput" ref="inputEl" v-model="desc" rows="4"
          placeholder="例如：公司拖欠工资 3 个月&#10;也可以描述：网上辱骂他人、高空抛物……"
          aria-label="描述一个行为"
          @keydown="e => { if(e.key === 'Enter' && (e.ctrlKey || e.metaKey)) submit() }"
        ></textarea>
        <div class="jleftAct">
          <button class="goBtn" @click="submit">开始判断</button>
          <span class="kbdHint">Ctrl / ⌘ + Enter 也可提交</span>
        </div>
        <ChipsRow class="jchips" label="示例：" :items="JUDGE_EXAMPLES" align="start" @select="it => openJudgment(it.value)" />
        <p class="jnote">演示数据 · AI 判断仅供参考，不构成法律意见</p>
      </aside>

      <!-- 右：分析图谱 -->
      <section class="jright" aria-label="分析图谱">
        <div v-if="hasResult" class="ghead">
          <b>{{ headName }}</b>
          <span class="demoTag">分析图谱 · 演示数据</span>
          <button class="linklike" @click="reset">重新输入</button>
        </div>

        <AnalysisGraph
          v-if="current"
          :judgment="current"
          :selected="selected"
          @select="selected = $event"
        />

        <div v-if="!hasResult" class="gempty">
          <svg width="38" height="38" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <circle cx="11" cy="6" r="2.4" stroke="#3D5CE5" stroke-width="1.8"/>
            <circle cx="5" cy="18" r="2.4" stroke="#3D5CE5" stroke-width="1.8"/>
            <circle cx="17" cy="18" r="2.4" stroke="#3D5CE5" stroke-width="1.8"/>
            <path d="M9.8 8 6.2 15.8M12.2 8l3.6 7.8M7.4 18h7.2" stroke="#3D5CE5" stroke-width="1.6" stroke-linecap="round"/>
          </svg>
          <b>输入行为，生成分析图谱</b>
          <p>左侧描述一个行为（或点击示例），右侧将生成行为定性、匹配法条、处罚与风险的推理图谱；点击图谱节点可查看结构化详情。</p>
        </div>

        <NoticeBox
          v-else-if="notFound"
          class="jnotice"
          :title="`演示原型暂未收录「${notFound}」的判断路线`"
        >
          <template #text>试试下方示例行为，或先到 <RouterLink class="linklike" :to="{ name: 'search' }">法条检索</RouterLink> 查条文。</template>
          <ChipsRow :items="JUDGE_EXAMPLES" @select="it => openJudgment(it.value)" />
        </NoticeBox>

        <GraphDetail v-if="detailNode" :key="selected" :node="detailNode" aria-live="polite" />
      </section>
    </div>
  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
