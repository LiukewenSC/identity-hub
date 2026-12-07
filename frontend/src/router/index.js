import { createRouter, createWebHashHistory } from 'vue-router'

import LoginPage from '../views/LoginPage.vue'
import PasswordForm from '../views/PasswordForm.vue'
import VerificationCodeForm from '../views/VerificationCodeForm.vue'
import AuthCallback from '../views/AuthCallback.vue'
import LoginSuccess from '../views/LoginSuccess.vue'
import SpHome from '../views/SpHome.vue'
import SpCallback from '../views/SpCallback.vue'

const routes = [
  { path: '/', redirect: '/login' },
  { path: '/login', name: 'Login', component: LoginPage },
  { path: '/password', name: 'Password', component: PasswordForm },
  { path: '/email-code', name: 'EmailCode', component: VerificationCodeForm, props: { channel: 'email' } },
  { path: '/sms-code', name: 'SmsCode', component: VerificationCodeForm, props: { channel: 'sms' } },
  // OIDC 回调后的通用完成页。
  { path: '/auth/callback', name: 'AuthCallback', component: AuthCallback },
  { path: '/loginSuccess', name: 'LoginSuccess', component: LoginSuccess },
  { path: '/sp', name: 'SpHome', component: SpHome },
  { path: '/sp/callback', name: 'SpCallback', component: SpCallback }
]

const router = createRouter({
  history: createWebHashHistory('/frontend/login/'),
  routes
})

export default router
