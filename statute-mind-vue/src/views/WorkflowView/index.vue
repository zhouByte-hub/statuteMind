<template>
  <section class="vflow" aria-label="工作流编排">
    <!-- 顶部工具栏 -->
    <div class="toolbar">
      <div class="left">
        <button class="back" aria-label="返回工作流首页" title="返回首页" @click="backHome">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M19 12H5m6-7-7 7 7 7"/></svg>
          <span>全部流程</span>
        </button>
        <i class="tsep" aria-hidden="true" />
        <input v-model="flowName" class="fname" aria-label="流程名称" placeholder="未命名流程">
        <transition name="fade"><span v-if="savedTick" class="saved">已自动保存</span></transition>
      </div>
      <div class="right">
        <button class="mini" @click="clearCanvas">清空画布</button>
        <button class="mini pri run" @click="openRun">
          <svg width="11" height="11" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 4.5 19.5 12 7 19.5v-15Z"/></svg>
          运行
        </button>
      </div>
    </div>

    <div ref="canvasWrap" class="canvasWrap">
      <WfNodePanel @add="onAddFromPanel" />

      <div class="flowArea" @dragover.prevent @drop="onDrop">
        <VueFlow
          v-model:nodes="nodes"
          v-model:edges="edges"
          class="cflow"
          :min-zoom="0.15"
          :max-zoom="2.2"
          :connection-radius="32"
          @connect="onConnect"
          @node-click="onNodeClick"
          @edge-click="onEdgeClick"
          @pane-click="onPaneClick"
        >
          <Background :gap="22" pattern-color="#D7DBE5" />
          <Controls position="bottom-left" />

          <template v-for="t in allTypes" :key="t" #[`node-${t}`]="p">
            <WfNode v-bind="p" @remove="removeNode(p.id)" />
          </template>
          <template #edge-wf="p">
            <WfEdge v-bind="p" @remove="removeEdge(p.id)" />
          </template>
        </VueFlow>

        <!-- 空画布引导 -->
        <div v-if="!nodes.length" class="emptyGuide">
          <b>画布还是空的</b>
          <p>从左侧节点库拖入节点开始编排</p>
        </div>

        <!-- 移动端提示 -->
        <p class="mobileTip">编排建议在桌面端进行，此处可预览与运行</p>
      </div>

      <WfConfigDrawer
        v-if="selected"
        :node="selected"
        :upstream="upstreamVars"
        @close="selectedId = null"
        @remove="removeNode(selectedId)"
      />

      <WfRunPanel
        :open="showRun" :running="running" :error="runErr"
        :ms="runMs" :answer="runAnswer" :fields="inputFields"
        :input="runInput" :logs="runLogs"
        @close="showRun = false" @run="doRun" @stop="stopRun"
      />
    </div>
  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
