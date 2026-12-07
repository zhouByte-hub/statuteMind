<template>
  <!-- 底部弹出的台账抽屉 -->
  <NDrawer
    :show="open" placement="bottom" :height="520" :auto-focus="false"
    @update:show="v => !v && emit('close')"
  >
    <NDrawerContent closable @close="emit('close')">
      <template #header>
        <div class="hd">
          <h2>导入任务台账</h2>
          <p>共 <b class="num-tab">{{ total }}</b> 条任务{{ running ? ' · 有进行中任务，自动刷新中' : '' }}</p>
        </div>
      </template>
      <template #header-extra>
        <NButton size="small" quaternary :loading="loading" @click="load">
          刷新
        </NButton>
      </template>

      <NSpin :show="loading">
        <NDataTable
          :columns="columns" :data="tasks" size="small"
          :bordered="false" :row-key="r => r.taskId"
          :row-class-name="r => r.taskId === logTask?.taskId ? 'sel-row' : ''"
          :bottom-right-bordered="false"
        >
          <template #empty>
            <NEmpty description="暂无导入任务 —— 到「知识库」上传文档后，任务会记录在这里" />
          </template>
        </NDataTable>
        <p v-if="errMsg" class="err" role="alert">{{ errMsg }}</p>
      </NSpin>

      <template #footer>
        <NPagination
          :page="page" :page-count="Math.max(1, Math.ceil(total / size))"
          :item-count="total" :page-size="size"
          :simple="true" @update:page="onPageChange"
        />
      </template>
    </NDrawerContent>
  </NDrawer>

  <!-- 右侧弹出的导入日志抽屉 -->
  <NDrawer
    :show="!!logTask" placement="right" :width="420" :auto-focus="false"
    @update:show="v => !v && (logTask = null)"
  >
    <NDrawerContent v-if="logTask" closable @close="logTask = null">
      <template #header>
        <div class="hd">
          <h2>导入日志</h2>
          <p :title="logTask.filenames.join('、')">{{ logTask.filenames.join('、') || '未知文件' }}</p>
        </div>
      </template>
      <div class="lMeta">
        <NTag size="small" bordered round>{{ logTask.taskStatus || '—' }}</NTag>
        <span class="num-tab">创建 {{ fmtTime(logTask.createTIme) }}</span>
        <span class="num-tab">更新 {{ fmtTime(logTask.updateTime) }}</span>
      </div>
      <div class="lBody">
        <div v-for="name in (logTask.filenames.length ? logTask.filenames : ['未知文件'])" :key="name" class="logRow">
          <NTag :type="fileLog(logTask, name).type" size="small" bordered round>{{ fileLog(logTask, name).label }}</NTag>
          <div class="fbody">
            <b>{{ name }}</b>
            <span>{{ fileLog(logTask, name).detail }}</span>
          </div>
        </div>
        <p class="tid">完整任务 ID：<code>{{ logTask.taskId }}</code></p>
      </div>
    </NDrawerContent>
  </NDrawer>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
