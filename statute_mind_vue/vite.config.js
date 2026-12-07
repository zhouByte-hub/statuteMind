import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'
import { dirname, resolve, basename } from 'node:path'
import { readFileSync } from 'node:fs'

/* SFC 拆分适配：compiler-sfc（vue 3.5）硬性禁止 <script setup src>，
 * 故在 vue 插件解析前把 <script setup src="./X.js"> 原位展开为
 * <script setup> + X.js 内容，使拆分出的同名 .js 以 SFC src 机制接入；
 * dev 下 .js 变更由 hotUpdate 映射到宿主 .vue 触发热更新。 */
const sfcSetupSrc = () => ({
  name: 'sfc-setup-src',
  enforce: 'pre',
  transform(code, id) {
    if (!id.endsWith('.vue') || !code.includes('<script setup src="')) return null
    return code.replace(/<script setup src="([^"]+)"><\/script>/g, (_, src) => {
      const body = readFileSync(resolve(dirname(id), src), 'utf-8').replace(/\r?\n$/, '')
      return `<script setup>\n${body}\n</script>`
    })
  },
  hotUpdate(ctx) {
    const { file, server } = ctx
    if (!file.endsWith('.js')) return
    const vuePath = file.slice(0, -3) + '.vue'
    const mod = server.moduleGraph.getModuleById(vuePath)
    if (!mod) return
    const tag = `<script setup src="./${basename(vuePath, '.vue')}.js">`
    try {
      if (!readFileSync(vuePath, 'utf-8').includes(tag)) return
    } catch { return }
    return [mod]
  }
})

// 后端 mind-core：9527 端口，context-path 为 /statuteMind；/api 统一代理规避跨域
const apiProxy = {
  target: 'http://localhost:9527',
  changeOrigin: true,
  rewrite: p => p.replace(/^\/api/, '/statuteMind')
}

export default defineConfig({
  plugins: [sfcSetupSrc(), vue()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) }
  },
  server: { proxy: { '/api': apiProxy } },
  preview: { proxy: { '/api': apiProxy } }
})
