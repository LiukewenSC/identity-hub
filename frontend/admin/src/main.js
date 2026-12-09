import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import AdminApp from './AdminApp.vue'
import router from './router/index.js'
import './admin.css'

// 管理页独立挂载：Element Plus 只进入管理端 bundle，登录页保持原样。
const app = createApp(AdminApp)
app.use(router)
app.use(ElementPlus, { locale: zhCn })
app.mount('#app')
