<template>
  <div v-if="job.active" class="impBubble" :class="tone" role="status" @mouseenter="onEnter" @mouseleave="onLeave">
    <span class="bIco" aria-hidden="true">
      <svg v-if="tone === 'ok'" width="16" height="16" viewBox="0 0 24 24" fill="none">
        <path d="m5 13 4 4L19 7" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"/>
      </svg>
      <svg v-else-if="tone === 'err'" width="16" height="16" viewBox="0 0 24 24" fill="none">
        <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
      </svg>
      <i v-else class="spin"></i>
    </span>
    <span class="bBody">
      <b>{{ job.name }}<em v-if="sizeTxt" class="num-tab">{{ sizeTxt }}</em></b>
      <span>{{ progressTxt }}</span>
      <i v-if="running" class="bBar"><em :style="{ width: barPct + '%' }"></em></i>
      <!-- 右下角「查看解析日志」：任务创建后（拿到 taskId）显示，打开任务台账并定位本任务 -->
      <span v-if="job.taskId" class="bFoot">
        <button class="bLog" @click="emit('viewLog')">
          查看解析日志
          <svg width="11" height="11" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="m9 6 6 6-6 6" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
        </button>
      </span>
    </span>
    <button v-if="!running" class="bClose" aria-label="关闭导入提示" @click="emit('dismiss')">
      <svg width="12" height="12" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
      </svg>
    </button>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
