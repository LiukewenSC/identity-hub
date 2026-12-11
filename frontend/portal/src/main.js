import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'
import PortalApp from './App.vue'
import router from './router/index.js'

// 用户端独立挂载：与管理端、登录页各自独立 bundle。
const app = createApp(PortalApp)
app.use(router)
app.use(ElementPlus, { locale: zhCn })
app.mount('#app')
