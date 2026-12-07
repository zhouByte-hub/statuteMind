<template>
  <section class="mon" aria-label="Agent 运行监控">
    <!-- 顶部横幅 -->
    <img class="hero" :src="headerImg" alt="运行监控" />

    <!-- 异常告警条 -->
    <div v-if="alerts.length" class="alarms" role="alert">
      <svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 2 1 21h22L12 2Zm0 7a1 1 0 0 1 1 1v4a1 1 0 1 1-2 0v-4a1 1 0 0 1 1-1Zm0 9.2a1.2 1.2 0 1 1 0-2.4 1.2 1.2 0 0 1 0 2.4Z"/></svg>
      <ul><li v-for="a in alerts" :key="a">{{ a }}</li></ul>
    </div>

    <!-- 一、任务执行状态 -->
    <section class="grp">
      <h2><i class="gi" />任务执行状态</h2>
      <div class="cards">
        <StatCard label="运行中任务" :value="runningNow" unit="个" :sub="runningNow ? view.active.map(t => TYPE_LABEL[t.type]).join('、') : '当前空闲'" :status="runningNow ? 'warn' : 'ok'" />
        <StatCard label="累计请求" :value="view.totals.requests" unit="次" sub="Agent 任务总发起数" />
        <StatCard label="工作流节点" :value="view.totals.nodes" unit="个" sub="已执行节点累计" />
        <StatCard label="未捕获异常" :value="view.lastError ? '有' : '无'" :status="view.lastError ? 'warn' : 'ok'" :sub="view.lastError ? view.lastError.msg : '近 8s 无异常'" />
      </div>
      <div class="charts two">
        <div class="chartbox">
          <h3>任务状态分布 <em>累计</em></h3>
          <DonutChart :items="taskStatus" center-label="任务" />
        </div>
        <div class="chartbox">
          <h3>最近任务 <em>新在前</em><button class="more" @click="showTasks = true">更多</button></h3>
          <ul class="tasks">
            <li v-for="t in view.tasks" :key="t.id">
              <span class="tk" :class="t.status">{{ t.status === 'success' ? '成功' : t.status === 'failed' ? '失败' : '跳过' }}</span>
              <span class="tn">{{ TYPE_LABEL[t.type] || t.type }}<em>{{ t.label }}</em></span>
              <span class="tm num-tab">{{ fmtTime(t.at) }}</span>
              <span class="tms num-tab">{{ t.ms }}ms</span>
            </li>
            <li v-if="!view.tasks.length" class="empty">暂无任务记录 —— 去发起一次法条检索或运行工作流试试</li>
          </ul>
        </div>
      </div>
    </section>

    <!-- 三、大模型推理 + 运行日历（各占 1/2） -->
    <div class="duo">
      <section class="grp">
        <h2><i class="gi" />大模型推理 <em class="gtag">工作流 LLM 节点实测</em></h2>
        <div class="cards four">
          <StatCard label="LLM 调用次数" :value="llmAgg.calls" unit="次" sub="最近 60 次滑动窗口" />
          <StatCard label="首 Token 延迟" :value="llmAgg.ttft ?? '—'" unit="ms" :status="llmTtftOk ? 'ok' : 'warn'" :sub="`最近一次 ${llmAgg.last ?? '—'}ms · 阈值 ≤ ${TH.ttftMax}ms`" />
          <StatCard label="平均生成速度" :value="llmAgg.speed ?? '—'" unit="字/s" sub="输出字符 / 生成耗时" />
          <StatCard label="平均输出长度" :value="llmAgg.outLen ?? '—'" unit="字" sub="单次生成字符数" />
        </div>
        <div class="charts two">
          <div class="chartbox">
            <h3>首 Token 延迟 <em>ms · 按调用</em></h3>
            <LineChart :series="[{ name: 'TTFT', color: '#C63A30', points: [...view.llm.ttft].reverse() }]" unit="ms" />
          </div>
          <div class="chartbox">
            <h3>生成速度 <em>字/s · 按调用</em></h3>
            <LineChart :series="[{ name: '生成速度', color: '#7A5AF8', points: [...view.llm.speed].reverse() }]" unit="字/s" />
          </div>
        </div>
      </section>

      <section class="grp">
        <h2><i class="gi" />运行日历 <em class="gtag">按日聚合 · 悬浮查看当日指标</em></h2>
        <div class="chartbox calbox">
          <CalendarPanel />
        </div>
      </section>
    </div>

    <!-- 四、性能与流量 -->
    <section class="grp">
      <h2><i class="gi" />性能与流量</h2>
      <div class="charts three">
        <div class="chartbox">
          <h3>响应延迟 <em>ms · 任务均值</em></h3>
          <LineChart :series="[{ name: '平均延迟', color: '#C63A30', points: view.series.latency }]" unit="ms" />
        </div>
        <div class="chartbox">
          <h3>请求吞吐量 <em>次/秒</em></h3>
          <LineChart :series="[{ name: '吞吐', color: '#2E9E5B', points: view.series.throughput }]" unit="次/s" />
        </div>
        <div class="chartbox">
          <h3>错误率 <em>%</em></h3>
          <LineChart :series="[{ name: '错误率', color: '#B25E00', points: view.series.errorRate }]" :max="100" unit="%" />
        </div>
      </div>
    </section>

    <!-- 导入任务台账：底部抽屉 + 逐文件日志右侧抽屉 -->
    <ImportTasksDrawer :open="showTasks" @close="showTasks = false" />

  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
