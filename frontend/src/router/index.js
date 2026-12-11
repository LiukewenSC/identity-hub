import { createRouter, createWebHashHistory } from 'vue-router'

import LoginPage from '../views/LoginPage.vue'
import PasswordForm from '../views/PasswordForm.vue'
import VerificationCodeForm from '../views/VerificationCodeForm.vue'
import AuthCallback from '../views/AuthCallback.vue'
import LoginSuccess from '../views/LoginSuccess.vue'

const routes = [
  { path: '/', redirect: '/login' },
  { path: '/login', name: 'Login', component: LoginPage },
  { path: '/password', name: 'Password', component: PasswordForm },
  { path: '/email-code', name: 'EmailCode', component: VerificationCodeForm, props: { channel: 'email' } },
  { path: '/sms-code', name: 'SmsCode', component: VerificationCodeForm, props: { channel: 'sms' } },
  // OIDC 回调后的通用完成页。
  { path: '/auth/callback', name: 'AuthCallback', component: AuthCallback },
  { path: '/loginSuccess', name: 'LoginSuccess', component: LoginSuccess }
]

const router = createRouter({
  history: createWebHashHistory('/frontend/login/'),
  routes
})

export default router
