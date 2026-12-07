import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

// 后端 mind-core：9527 端口，context-path 为 /statuteMind；/api 统一代理规避跨域
const apiProxy = {
  target: 'http://localhost:9527',
  changeOrigin: true,
  rewrite: p => p.replace(/^\/api/, '/statuteMind')
}

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) }
  },
  server: { proxy: { '/api': apiProxy } },
  preview: { proxy: { '/api': apiProxy } }
})
