import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'
import { resolve } from 'node:path'

// 用户门户独立入口：root 指向 frontend/portal，构建产物输出到 portal-web 模块的 static/frontend/portal。
const frontendRoot = fileURLToPath(new URL('.', import.meta.url))

export default defineConfig({
  root: resolve(frontendRoot, 'portal'),
  plugins: [vue()],
  base: '/frontend/portal/',
  server: {
    port: 5175,
    proxy: {
      '/api': 'http://localhost:9001',
      '/application': 'http://localhost:9001'
    }
  },
  build: {
    outDir: resolve(frontendRoot, '../apps/identity-hub-portal-web/src/main/resources/static/frontend/portal'),
    emptyOutDir: true
  }
})
