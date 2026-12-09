<template>
  <div class="gdetail">
    <div class="gdhead">
      <span class="gtag" :class="node.cls">{{ node.tag }}</span>
      <b>{{ node.title }}</b>
      <span v-if="node.lib" class="gdact">
        <button class="mini" @click="openLibrary(node.lib)">在知识库查看</button>
        <button class="mini" @click="openSearch(node.q)">去检索</button>
      </span>
    </div>
    <dl class="jrows">
      <div v-for="(r, i) in node.rows" :key="i" class="jrow">
        <dt>{{ r[0] }}</dt>
        <dd>{{ r[1] }}<small v-if="r[2]">{{ r[2] }}</small></dd>
      </div>
    </dl>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
