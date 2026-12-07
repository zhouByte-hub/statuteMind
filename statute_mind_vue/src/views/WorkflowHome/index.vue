<template>
  <section class="whome" aria-label="工作流">

    <div class="main">
      <div class="mnew">
        <NButton class="new" type="primary" @click="onAdd">
          <template #icon>
            <i class="ic"><svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg></i>
          </template>
          新建流程
        </NButton>
      </div>
      <div class="rows">
        <NEmpty v-if="!flows.length" class="empty" description="还没有流程，点右上「新建流程」开始编排" />
        <article
          v-for="(f, i) in flows" :key="f.id"
          class="row" tabindex="0" role="button"
          :style="{ '--i': i }"
          :aria-label="`打开流程 ${f.name}`"
          @click="open(f.id)" @keydown.enter="open(f.id)"
        >
          <div class="rthumb" aria-hidden="true">
            <svg v-if="f.pv" class="pv" :viewBox="f.pv.viewBox" preserveAspectRatio="xMidYMid meet">
              <path
                v-for="(d, j) in f.pv.lines" :key="j"
                :d="d" fill="none" stroke="#C6CCDA" stroke-width="7" stroke-linecap="round"
              />
              <g v-for="(r, j) in f.pv.rects" :key="'n' + j">
                <rect :x="r.x" :y="r.y" :width="r.w" :height="r.h" rx="14" fill="#fff" :stroke="r.c" stroke-width="5" stroke-opacity=".55" />
                <circle :cx="r.x + 32" :cy="r.y + r.h / 2" r="14" :fill="r.c" />
                <text :x="r.x + 56" :y="r.y + r.h / 2 + 11" fill="#2A3346" font-size="28" font-weight="600">{{ r.label }}</text>
              </g>
            </svg>
            <span v-else class="blank">空白流程</span>
          </div>
          <div class="rmain">
            <b class="rname">{{ f.name }}</b>
            <span class="rchain">{{ chain(f) || '尚无节点，进入编排添加' }}</span>
          </div>
          <div class="rmeta">
            <span class="rtags">
              <NTag size="tiny" round :bordered="false">{{ f.nodes.length }} 节点</NTag>
              <NTag size="tiny" round :bordered="false">{{ f.edges.length }} 连线</NTag>
            </span>
            <span class="num-tab">编辑于{{ ago(f.updatedAt) || '未知' }}</span>
            <span class="num-tab">创建 {{ fmtDate(f.createdAt) }} · 上次运行 {{ f.lastRunAt ? ago(f.lastRunAt) : '未运行' }}</span>
          </div>
          <NPopconfirm @positive-click="doDelete(f)">
            <template #trigger>
              <button class="del" aria-label="删除流程" title="删除流程" @click.stop>
                <svg viewBox="0 0 24 24" width="12" height="12" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>
              </button>
            </template>
            删除「{{ f.name }}」后不可恢复，确定吗？
          </NPopconfirm>
          <svg class="chev" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true"><path d="M9 6l6 6-6 6"/></svg>
        </article>
      </div>
    </div>

    <!-- 右栏：顶部独立新建按钮 + 时间维度的动态与运行观测（与行内静态信息不重复） -->
    <aside class="panel" aria-label="工作流动态与运行观测">
      <div class="pnew">
        <NButton class="new" type="primary" block @click="onAdd">
          <template #icon>
            <i class="ic"><svg viewBox="0 0 24 24" width="13" height="13" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" aria-hidden="true"><path d="M12 5v14M5 12h14"/></svg></i>
          </template>
          新建流程
        </NButton>
      </div>
      <div class="panelIn">
        <p class="psec">最近动态</p>
        <div v-if="events.length" class="evtl">
          <NTimeline>
            <NTimelineItem v-for="(e, i) in events" :key="i" :time="ago(e.at)">
              编辑了「{{ e.name }}」
            </NTimelineItem>
          </NTimeline>
        </div>
        <p v-else class="ecap">暂无动态，编辑流程后显示</p>

        <p class="psec">运行记录</p>
        <div v-if="runs.length" class="runrows">
          <div v-for="t in runs" :key="t.id" class="runrow">
            <i :class="t.status"></i>
            <div class="rinfo">
              <b>{{ t.label }}</b>
              <span class="num-tab">{{ ago(t.at) }}</span>
            </div>
            <NTag size="tiny" round :bordered="false" :type="RUN_TYPE[t.status] || 'default'">{{ RUN_TXT[t.status] || '跳过' }}</NTag>
            <em class="num-tab">{{ t.ms }} ms</em>
          </div>
        </div>
        <p v-else class="ecap">进入编排页运行流程后，这里记录每次执行的耗时与状态</p>

        <p class="psec">模型推理</p>
        <template v-if="llmStats">
          <div class="mstats">
            <div><b class="num-tab">{{ llmStats.ttft }}</b><span>ms 首字</span></div>
            <div><b class="num-tab">{{ llmStats.speed }}</b><span>字/秒</span></div>
            <div><b class="num-tab">{{ llmStats.outLen }}</b><span>字输出</span></div>
          </div>
          <p class="ecap num-tab">近 {{ llmStats.calls }} 次调用实测</p>
        </template>
        <p v-else class="ecap">运行含大模型节点的流程后，这里显示实测指标</p>

        <RouterLink class="mlink" :to="{ name: 'monitor' }">查看运行监控 →</RouterLink>
      </div>
    </aside>
  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
