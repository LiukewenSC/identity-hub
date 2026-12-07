import { createApp } from 'vue'
import AdminApp from './AdminApp.vue'
import './admin.css'

// 管理页单独挂载，不复用登录页路由。
createApp(AdminApp).mount('#app')
