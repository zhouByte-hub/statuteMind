<template>
  <div class="gwrap">
    <div :key="judgment.q" ref="canvasEl" class="gcanvas">
      <svg ref="svgEl" class="gedges" aria-hidden="true" :viewBox="vb">
        <defs>
          <marker id="garr" viewBox="0 0 8 8" refX="6.5" refY="4" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
            <path d="M0,0L8,4L0,8z" fill="#3D5CE5" opacity=".5"/>
          </marker>
        </defs>
        <path
          v-for="(e, i) in edges" :key="i"
          :d="e.d" pathLength="1" marker-end="url(#garr)"
          :style="{ '--d': e.delay + 's' }"
        />
      </svg>
      <div class="gcols">
        <div v-for="(col, ci) in GRAPH_COLS" :key="ci" class="gcol">
          <button
            v-for="id in col" :key="id"
            :ref="el => (nodeEls[id] = el)"
            class="gnode"
            :class="{ root: node(id).root, sel: selected === id }"
            :style="{ '--i': ci }"
            :aria-label="`查看${node(id).tag}节点：${node(id).title}`"
            @click="$emit('select', id)"
          >
            <span class="gtag" :class="node(id).cls">{{ node(id).tag }}</span>
            <b class="gtitle">{{ node(id).title }}</b>
            <span class="gsub">{{ node(id).sub }}</span>
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup src="./index.js"></script>

<style scoped src="./index.css"></style>
