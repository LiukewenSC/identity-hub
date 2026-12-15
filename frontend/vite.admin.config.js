import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'
import { resolve } from 'node:path'

// 管理页独立入口：root 指向 frontend/admin，构建产物输出到 admin-web 模块的 static/frontend/admin。
// 这样登录页的 base、构建产物和回调地址都不受影响。
const frontendRoot = fileURLToPath(new URL('.', import.meta.url))

export default defineConfig({
  root: resolve(frontendRoot, 'admin'),
  plugins: [vue()],
  base: '/frontend/admin/',
  server: {
    port: 5174,
    proxy: {
      '/api': 'http://localhost:9001',
      '/application': 'http://localhost:9001'
    }
  },
  build: {
    outDir: resolve(frontendRoot, '../apps/identity-hub-admin-web/src/main/resources/static/frontend/admin'),
    emptyOutDir: true
  }
})
