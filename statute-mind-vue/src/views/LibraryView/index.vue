<template>
  <section class="vlib" aria-label="知识库">
    <div class="libWrap">
      <div class="libHeadRow">
        <h1>知识库</h1>
        <!-- 知识库内容搜索框（本地过滤当前列表） -->
        <div class="libSearch">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <circle cx="11" cy="11" r="7" stroke="currentColor" stroke-width="2"/>
            <path d="m20 20-3.5-3.5" stroke="currentColor" stroke-width="2" stroke-linecap="round"/>
          </svg>
          <input v-model="q" type="search" placeholder="搜索知识库：法规名 / 条号 / 主题 / 关键词 / 正文" aria-label="搜索知识库内容">
          <button v-if="q" class="clr" aria-label="清空搜索" @click="q = ''">
            <svg width="12" height="12" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M6 6l12 12M18 6 6 18" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/>
            </svg>
          </button>
        </div>
        <!-- ≤1200px 右栏隐藏时的上传入口兜底 -->
        <button
          class="drop dropN" aria-label="上传文档扩充知识库"
          @click="openModal"
          @dragover.prevent="over = true" @dragenter.prevent="over = true"
          @dragleave.prevent="over = false" @drop.prevent="onDrop"
        >
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M12 16V5m0 0 4 4m-4-4-4 4" stroke="#4E6EF2" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M4 15v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3" stroke="#4E6EF2" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
          <span>上传文档<span>点击或拖入</span></span>
        </button>
      </div>
      <p class="libMeta">
        精选内置 <b class="num-tab">{{ STATUTES.length }}</b> 条真实条文节引 + 导入 <b class="num-tab">{{ store.uploaded.length }}</b> 条演示条目，可被「法条检索」与「行为判断」引用；上传经后端分片直传，解析入库为异步任务。
      </p>
      <ChipsRow class="catChips" :items="catItems" align="start" @select="it => store.setFilter(it.value)" />
      <p class="meta">
        <template v-if="q.trim()">搜索“{{ q.trim() }}” · 命中 <b class="num-tab">{{ filtered.length }}</b> 条</template>
        <template v-else>{{ store.catFilter === '全部' ? `按法规分类 · ${rows.length} 组` : store.catFilter }} · 共 {{ filtered.length }} 条 · 演示数据</template>
      </p>
      <!-- 搜索无命中空态 -->
      <div v-if="q.trim() && !rows.length" class="empty">
        未找到与“{{ q.trim() }}”相关的内容，换个关键词试试
      </div>
      <div v-for="g in rows" :key="g.name" class="lgroup">
        <h2>{{ g.name }}<span class="num-tab">{{ g.items.length }} 条</span></h2>
        <LibRow v-for="r in g.items" :key="r.s.id" :s="r.s" :index="r.i" :flash-seq="flashSeqs[r.s.id] || 0" />
      </div>
    </div>

    <!-- 右侧栏（宽屏显示）：上传入口 + 分类分布 + 重点条文 + 上传指引 -->
    <aside class="rail" aria-label="知识库分类与指引">
      <div class="railIn">
        <!-- 上传文档入口（位于分类分布上方） -->
        <button
          class="drop" :class="{ over }" aria-label="上传文档扩充知识库"
          @click="openModal"
          @dragover.prevent="over = true" @dragenter.prevent="over = true"
          @dragleave.prevent="over = false" @drop.prevent="onDrop"
        >
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M12 16V5m0 0 4 4m-4-4-4 4" stroke="#4E6EF2" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M4 15v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3" stroke="#4E6EF2" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
          <span>上传文档，扩充知识库<span>点击填写上传信息或拖入文件</span></span>
        </button>
        <div class="card">
          <h2>分类分布</h2>
          <button v-for="c in distItems" :key="c.name" class="navrow" @click="store.setFilter(c.name)">
            <b>{{ c.name }}</b><span class="cnt num-tab">{{ c.n }} 条</span>
          </button>
        </div>
        <div class="card">
          <h2>最新法规条文</h2>
          <div class="tl">
            <div v-for="g in tlGroups" :key="g.year" class="tlyear">
              <span class="tly num-tab">{{ g.year }}</span>
              <button v-for="s in g.items" :key="s.id" class="tlrow" @click="openStatute(s.id)">
                <b>{{ s.law }}{{ s.art }}</b>
                <em class="num-tab">{{ s.date }}</em>
              </button>
            </div>
          </div>
        </div>
        <div class="card">
          <h2>上传指引</h2>
          <p class="gr"><b>支持格式</b>{{ allowedExt.map(e => e.toUpperCase()).join(' · ') }}</p>
          <p class="gr"><b>上传方式</b>点击选择，或直接拖入文件</p>
          <p class="gr"><b>入库流程</b>分片直传 → 合并校验 → 异步解析入库</p>
          <p class="gcap">当前 内置 {{ STATUTES.length }} 条 · 导入 {{ store.uploaded.length }} 条 · 文档经解析、切分后进入检索与判断链路</p>
        </div>
      </div>
    </aside>

    <!-- 上传拟态框：文件上传区 + 类型下拉框 + 描述框，右下角取消/上传 -->
    <div v-if="showUp" class="mOverlay" @click.self="closeModal">
      <div class="modal" role="dialog" aria-modal="true" aria-label="上传文档">
        <h2 class="mTitle">上传文档</h2>
        <!-- 文件上传区：点击选择或拖入 -->
        <button
          class="mDrop" :class="{ over: mOver, filled: picked }"
          @click="pickFile"
          @dragover.prevent="mOver = true" @dragenter.prevent="mOver = true"
          @dragleave.prevent="mOver = false" @drop.prevent="onModalDrop"
        >
          <svg width="26" height="26" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M12 16V5m0 0 4 4m-4-4-4 4" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
            <path d="M4 15v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
          </svg>
          <template v-if="picked">
            <b>{{ picked.name }}</b>
            <span class="num-tab">{{ (picked.size / 1024).toFixed(1) }} KB · 点击可重新选择</span>
          </template>
          <template v-else>
            <b>点击选择或拖入文件</b>
            <span>支持 {{ allowedExt.map(e => e.toUpperCase()).join(' · ') }}</span>
          </template>
        </button>
        <p v-if="extErr" class="mErr" role="alert">{{ extErr }}</p>
        <input ref="fileEl" type="file" :accept="allowedExt.map(e => '.' + e).join(',')" class="filePick" aria-hidden="true" tabindex="-1" @change="onModalPick">
        <!-- 类型下拉框（自绘：按钮 + 浮层选项列表） -->
        <div class="mField">
          <span id="upTypeLab">文档类型</span>
          <div ref="typeWrap" class="mSelect">
            <button type="button" class="mSelectBtn" aria-haspopup="listbox" :aria-expanded="typeOpen" aria-labelledby="upTypeLab" @click="typeOpen = !typeOpen">
              {{ upType }}
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true" :class="{ rot: typeOpen }">
                <path d="m6 9 6 6 6-6" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>
              </svg>
            </button>
            <ul v-if="typeOpen" class="mSelectList" role="listbox" aria-labelledby="upTypeLab">
              <li v-for="t in typeItems" :key="t">
                <button type="button" role="option" :aria-selected="t === upType" :class="{ on: t === upType }" @click="pickType(t)">
                  {{ t }}
                  <svg v-if="t === upType" width="14" height="14" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <path d="m5 13 4 4L19 7" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
                  </svg>
                </button>
              </li>
            </ul>
          </div>
        </div>
        <!-- 描述框 -->
        <label class="mField">
          <span>文档描述</span>
          <textarea v-model="upDesc" rows="3" maxlength="120" placeholder="一句话说明文档内容，便于后续检索（可选）" aria-label="文档描述"></textarea>
        </label>
        <div class="mFoot">
          <span class="mHint">{{ picked && !extErr ? '5MB 一片 · 断点续传 · 合并后 MD5 校验' : (picked ? '请更换受支持的文件格式' : '请先选择要上传的文件') }}</span>
          <div class="mBtns">
            <button class="btnGhost" @click="closeModal">取消</button>
            <button class="btnPri" :disabled="!picked || !!extErr || uploading" @click="confirmUpload">上传</button>
          </div>
        </div>
      </div>
    </div>

    <!-- 导入进度：右上角悬浮气泡 + 任务台账抽屉（查看解析日志入口） -->
    <ImportProgress :job="job" @dismiss="dismissJob" @view-log="showLedger = true" />
    <ImportTasksDrawer :open="showLedger" :focus-task-id="job.taskId" @close="showLedger = false" />
  </section>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
