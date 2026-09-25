import { createRouter, createWebHashHistory } from 'vue-router'

import LoginPage from '../views/LoginPage.vue'
import PasswordForm from '../views/PasswordForm.vue'
import MockOidcCallback from '../views/MockOidcCallback.vue'
import LoginSuccess from '../views/LoginSuccess.vue'
import SpHome from '../views/SpHome.vue'
import SpCallback from '../views/SpCallback.vue'

const routes = [
  { path: '/', redirect: '/login' },
  { path: '/login', name: 'Login', component: LoginPage },
  { path: '/password', name: 'Password', component: PasswordForm },
  { path: '/mock-oidc-callback', name: 'MockOidcCallback', component: MockOidcCallback },
  { path: '/loginSuccess', name: 'LoginSuccess', component: LoginSuccess },
  { path: '/sp', name: 'SpHome', component: SpHome },
  { path: '/sp/callback', name: 'SpCallback', component: SpCallback }
]

const router = createRouter({
  history: createWebHashHistory('/frontend/login/'),
  routes
})

export default router
