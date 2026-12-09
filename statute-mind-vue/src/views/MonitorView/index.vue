<template>
  <section class="mon" aria-label="Agent 运行监控">

    <!-- 顶部指挥舱：标题 + 健康状态 + 核心指标 -->
    <header class="mhead">
      <div class="mheadIn">
        <div class="mtop">
          <div class="mtitle">
            <p class="eyebrow">STATUTEMIND · AGENT OBSERVABILITY</p>
            <h1>运行监控</h1>
            <p class="mdesc">法条检索、行为判断、知识库导入与工作流编排的实时运行态势</p>
          </div>
          <div class="mctrl">
            <span class="pill" :class="alerts.length ? 'bad' : 'ok'"><i />{{ alerts.length ? `${alerts.length} 项告警` : '运行正常' }}</span> 
          </div>
        </div>

        <div class="kpis">
          <div v-for="k in headKpis" :key="k.label" class="kpi">
            <span class="kl">{{ k.label }}</span>
            <span class="kv num-tab">{{ k.value }}<small v-if="k.unit">{{ k.unit }}</small></span>
            <span class="ks">{{ k.sub }}</span>
          </div>
        </div>
      </div>
    </header>

    <div class="mbody">

      <!-- 异常告警条 -->
      <div v-if="alerts.length" class="alarms" role="alert">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 2 1 21h22L12 2Zm0 7a1 1 0 0 1 1 1v4a1 1 0 1 1-2 0v-4a1 1 0 0 1 1-1Zm0 9.2a1.2 1.2 0 1 1 0-2.4 1.2 1.2 0 0 1 0 2.4Z"/></svg>
        <ul><li v-for="a in alerts" :key="a">{{ a }}</li></ul>
      </div>

      <!-- 01 任务执行态势 -->
      <section class="blk">
        <header class="bhead">
          <span class="no">01</span>
          <h2>任务执行态势</h2>
          <p>Agent 任务发起量、完成结果与类型构成</p>
        </header>

        <div class="cards four">
          <StatCard label="运行中任务" :value="runningNow" unit="个" :tag="runningNow ? '执行中' : '空闲'"
            :sub="runningNow ? view.active.map(t => TYPE_LABEL[t.type]).join('、') : '当前无任务在执行'"
            :status="runningNow ? 'warn' : 'ok'" />
          <StatCard label="累计请求" :value="view.totals.requests" unit="次" sub="Agent 任务总发起数" />
          <StatCard label="工作流节点" :value="view.totals.nodes" unit="个" sub="已执行节点累计" />
          <StatCard label="未捕获异常" :value="view.lastError ? '有' : '无'" :tag="view.lastError ? '需排查' : '近 8s'"
            :status="view.lastError ? 'warn' : 'ok'" :sub="view.lastError ? view.lastError.msg : '近 8s 无异常'" />
        </div>

        <div class="split">
          <div class="col">
            <div class="chartbox">
              <h3>任务状态分布 <em>累计</em></h3>
              <DonutChart :items="taskStatus" :center-value="successRate == null ? '—' : successRate + '%'" center-label="成功率" />
            </div>
            <div class="chartbox">
              <h3>任务耗时分布 <em>最近 {{ view.recent.length }} 条 · 阈值 {{ TH.latencyMax }}ms</em></h3>
              <ul class="dist">
                <li v-for="d in latencyDist" :key="d.label">
                  <span class="dn"><i :style="{ background: d.color }" />{{ d.label }}</span>
                  <span class="dbar"><i :style="{ width: d.value / latencyMax * 100 + '%', background: d.color }" /></span>
                  <b class="num-tab">{{ d.value }}</b>
                </li>
              </ul>
            </div>
          </div>

          <div class="chartbox">
            <h3>最近任务 <em>新在前</em><button class="more" @click="showTasks = true">导入台账 →</button></h3>
            <div class="tscroll">
              <table class="tbl">
                <thead>
                  <tr><th>状态</th><th>类型</th><th>任务</th><th class="r">耗时</th><th class="r">时间</th></tr>
                </thead>
                <tbody>
                  <tr v-for="t in view.tasks" :key="t.id">
                    <td><span class="st" :class="t.status">{{ t.status === 'success' ? '成功' : t.status === 'failed' ? '失败' : '跳过' }}</span></td>
                    <td><span class="ty"><i :style="{ background: TYPE_COLOR(t.type) }" />{{ TYPE_LABEL[t.type] || t.type }}</span></td>
                    <td class="tn" :title="t.label">{{ t.label || '—' }}</td>
                    <td class="r">
                      <span class="ms num-tab">
                        <span class="mbar"><i :style="{ width: msPct(t.ms) + '%', background: t.ms > TH.latencyMax ? 'var(--bad)' : 'var(--pri)' }" /></span>
                        {{ t.ms }}ms
                      </span>
                    </td>
                    <td class="r tm num-tab">{{ fmtTime(t.at) }}</td>
                  </tr>
                  <tr v-if="!view.tasks.length">
                    <td colspan="5" class="empty">暂无任务记录 —— 去发起一次法条检索或运行工作流试试</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </section>

      <!-- 02 检索与入库质量 + 运行日历 -->
      <section class="blk">
        <header class="bhead">
          <span class="no">02</span>
          <h2>检索与入库质量</h2>
          <p>法条检索命中情况与知识库文档解析成功率</p>
        </header>

        <div class="split rev">
          <div class="col">
            <div class="cards two">
              <StatCard label="今日法条检索" :value="rag.n" unit="次" :sub="`有命中 ${rag.hit} 次`" />
              <StatCard label="检索命中率" :value="rag.rate ?? '—'" :unit="rag.rate == null ? '' : '%'"
                :status="rag.rate != null && rag.rate < 80 ? 'warn' : 'ok'" sub="有命中结果的检索占比" />
              <StatCard label="平均命中条数" :value="rag.avgHits ?? '—'" unit="条" sub="单次检索返回的法条数" />
              <StatCard label="文档解析成功率" :value="imp.rate ?? '—'" :unit="imp.rate == null ? '' : '%'"
                :sub="`今日导入 ${imp.n} 次 · 成功 ${imp.ok} 次`" />
            </div>

            <div class="chartbox">
              <h3>
                近 7 日运行量 <em>按日聚合</em>
                <span class="wleg"><i class="w1" />任务数<i class="w2" />法条检索</span>
              </h3>
              <div class="week">
                <div
                  v-for="d in week" :key="d.key" class="wcol"
                  :title="`${d.label}：任务 ${d.t} 个 · 法条检索 ${d.rag} 次`"
                >
                  <div class="wbars">
                    <i class="w1" :style="{ height: d.t / weekMax * 100 + '%' }" />
                    <i class="w2" :style="{ height: d.rag / weekMax * 100 + '%' }" />
                  </div>
                  <span class="wl" :class="{ on: d.label === '今日' }">{{ d.label }}</span>
                </div>
              </div>
            </div>
          </div>

          <div class="chartbox calbox">
            <h3>运行日历 <em>按日热度 · 悬浮查看当日指标</em></h3>
            <CalendarPanel />
          </div>
        </div>
      </section>

      <!-- 03 大模型推理 -->
      <section class="blk">
        <header class="bhead">
          <span class="no">03</span>
          <h2>大模型推理</h2>
          <p>工作流 LLM 节点实测：首 Token 延迟、生成速度与输出长度</p>
        </header>

        <div class="cards four">
          <StatCard label="LLM 调用次数" :value="llmAgg.calls" unit="次" sub="最近 60 次滑动窗口" />
          <StatCard label="首 Token 延迟" :value="llmAgg.ttft ?? '—'" unit="ms" :tag="`阈值 ≤ ${TH.ttftMax}ms`"
            :status="llmTtftOk ? 'ok' : 'warn'" :sub="`最近一次 ${llmAgg.last ?? '—'}ms`" />
          <StatCard label="平均生成速度" :value="llmAgg.speed ?? '—'" unit="字/s" sub="输出字符 / 生成耗时" />
          <StatCard label="平均输出长度" :value="llmAgg.outLen ?? '—'" unit="字" sub="单次生成字符数" />
        </div>

        <div class="charts three">
          <div class="chartbox">
            <h3>首 Token 延迟 <em>ms · 按调用</em></h3>
            <LineChart
              :series="[{ name: 'TTFT', color: '#7A5AF8', points: [...view.llm.ttft].reverse() }]"
              unit="ms" :threshold="TH.ttftMax" :threshold-label="`阈值 ${TH.ttftMax}ms`" :x-labels="['较早', '最近']"
            />
          </div>
          <div class="chartbox">
            <h3>生成速度 <em>字/s · 按调用</em></h3>
            <LineChart
              :series="[{ name: '生成速度', color: '#0E9AA7', points: [...view.llm.speed].reverse() }]"
              unit="字/s" :x-labels="['较早', '最近']"
            />
          </div>
          <div class="chartbox">
            <h3>输出长度 <em>字 · 按调用</em></h3>
            <LineChart
              :series="[{ name: '输出长度', color: '#C77700', points: [...view.llm.outLen].reverse() }]"
              unit="字" :x-labels="['较早', '最近']"
            />
          </div>
        </div>
      </section>

      <!-- 04 性能与流量 -->
      <section class="blk">
        <header class="bhead">
          <span class="no">04</span>
          <h2>性能与流量</h2>
          <p>最近 60 秒按秒聚合的服务质量</p>
        </header>

        <div class="charts three">
          <div class="chartbox">
            <h3>响应延迟 <em>ms · 任务均值</em></h3>
            <LineChart
              :series="[{ name: '平均延迟', color: '#3D5CE5', points: view.series.latency }]"
              unit="ms" :threshold="TH.latencyMax" :threshold-label="`阈值 ${TH.latencyMax}ms`" :x-labels="['60 秒前', '现在']"
            />
          </div>
          <div class="chartbox">
            <h3>请求吞吐量 <em>次/秒</em></h3>
            <LineChart
              :series="[{ name: '吞吐', color: '#1F9D62', points: view.series.throughput }]"
              unit="次/s" :x-labels="['60 秒前', '现在']"
            />
          </div>
          <div class="chartbox">
            <h3>错误率 <em>%</em></h3>
            <LineChart
              :series="[{ name: '错误率', color: '#D43D33', points: view.series.errorRate }]"
              :max="100" unit="%" :threshold="TH.errRateMax" :threshold-label="`阈值 ${TH.errRateMax}%`" :x-labels="['60 秒前', '现在']"
            />
          </div>
        </div>
      </section>

    </div>

    <!-- 导入任务台账：底部抽屉 + 逐文件日志右侧抽屉 -->
    <ImportTasksDrawer :open="showTasks" @close="showTasks = false" />

  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
