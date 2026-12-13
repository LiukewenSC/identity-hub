import { createRouter, createWebHashHistory } from 'vue-router'

import PortalHomePage from '../views/PortalHomePage.vue'
import ProfilePlaceholderPage from '../views/ProfilePlaceholderPage.vue'
import SetPasswordPage from '../views/SetPasswordPage.vue'
import OidcCallbackPage from '../views/OidcCallbackPage.vue'

// 门户路由：hash 模式与管理端一致，避免静态部署时需要 SPA fallback。
const routes = [
  { path: '/', name: 'portal-home', component: PortalHomePage },
  { path: '/profile', name: 'portal-profile', component: ProfilePlaceholderPage },
  { path: '/password', name: 'portal-password', component: SetPasswordPage },
  { path: '/oidc/callback', name: 'portal-oidc-callback', component: OidcCallbackPage },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

export default router
