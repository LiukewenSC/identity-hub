import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  base: '/frontend/login/',
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/oauth': 'http://localhost:8080',
      '/oidc': 'http://localhost:8080',
      '/sp': 'http://localhost:8080'
    }
  },
  build: {
    outDir: '../src/main/resources/static/frontend/login',
    emptyOutDir: true
  }
})
