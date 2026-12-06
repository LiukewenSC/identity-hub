import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  base: '/frontend/login/',
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:9001',
      '/oauth': 'http://localhost:9001',
      '/oidc': 'http://localhost:9001',
      '/sp': 'http://localhost:9001'
    }
  },
  build: {
    outDir: '../sso-server/src/main/resources/static/frontend/login',
    emptyOutDir: true
  }
})
