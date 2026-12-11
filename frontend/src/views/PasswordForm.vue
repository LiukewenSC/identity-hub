<template>
  <div class="page-center">
    <div class="card">
      <h1 class="card-title">Enter Credentials</h1>
      <p class="card-subtitle">Sign in with your username and password</p>

      <div v-if="error" class="msg-error">{{ error }}</div>
      <div v-if="accessDenied" class="msg-error">您没有访问该应用的权限，请联系管理员授权。</div>

      <form v-else @submit.prevent="onSubmit">
        <div class="form-group">
          <label class="form-label" for="username">Username</label>
          <input
            id="username"
            v-model="username"
            class="form-input"
            type="text"
            placeholder="Enter your username"
            autocomplete="username"
            required
          />
        </div>

        <div class="form-group">
          <label class="form-label" for="password">Password</label>
          <input
            id="password"
            v-model="password"
            class="form-input"
            type="password"
            placeholder="Enter your password"
            autocomplete="current-password"
            required
          />
        </div>

        <button
          type="submit"
          class="btn btn-primary"
          :disabled="submitting || !username || !password"
        >
          <span v-if="submitting" class="spinner" style="width:18px;height:18px;border-width:2px;"></span>
          {{ submitting ? 'Signing in…' : 'Sign In' }}
        </button>
      </form>

      <div style="margin-top: 16px; text-align: center;">
        <button class="btn btn-ghost" @click="goBack">← Back to authentication plugin instances</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authenticate, finishFirstAuth, fetchResult } from '../api/login.js'
import { getLoginStateId, getAuthTraceId, clearAuthTraceId, clearLoginStateId } from '../utils/storage.js'
import { handleCsrdRedirect } from '../utils/csrd.js'

const route = useRoute()
const router = useRouter()

const traceId = route.query.traceId
const authenticationPluginInstanceId = route.query.authenticationPluginInstanceId

const username = ref('')
const password = ref('')
const error = ref('')
const accessDenied = ref(false)
const submitting = ref(false)

async function onSubmit() {
  if (!traceId || !authenticationPluginInstanceId) {
    error.value = 'Missing traceId or authenticationPluginInstanceId — go back and select an authentication plugin instance.'
    return
  }
  // 只接受当前标签页 begin 阶段创建的 trace，避免串用其他流程的认证轨迹。
  if (traceId !== getAuthTraceId()) {
    error.value = 'This password form does not match the authentication trace started in this tab.'
    return
  }

  submitting.value = true
  error.value = ''

  try {
    // 1. 通过统一凭据端点校验密码；失败由 axios 错误路径统一处理。
    await authenticate({
      traceId,
      credential: {
        type: 'password',
        values: {
          username: username.value,
          password: password.value
        }
      },
      authenticationPluginInstanceId
    })

    // 2. 完成第一步认证
    const loginStateId = getLoginStateId()
    if (!loginStateId) {
      error.value = 'Login state lost — please start over.'
      submitting.value = false
      return
    }

    const finishRes = await finishFirstAuth(loginStateId, traceId)
    const finishData = finishRes.data?.data || finishRes.data
    const nextStage = finishData?.currentSteps?.stage
    // finish 已消费 trace，立即清除当前标签页的临时关联。
    clearAuthTraceId()

    // 3. 处理下一阶段
    if (nextStage === 'LOGIN_COMPLETE') {
      const resultRes = await fetchResult(loginStateId)
      const resultData = resultRes.data?.data || resultRes.data
      clearLoginStateId()

      if (resultData.crossSiteRedirectDirective) {
        handleCsrdRedirect(resultData.crossSiteRedirectDirective)
      } else {
        router.push('/loginSuccess')
      }
    } else {
      // 流程继续（例如 2FA）时回到登录页处理
      router.push({ path: '/login', query: { loginStateId } })
    }
  } catch (err) {
    console.error('[PasswordForm] submit error:', err)
    const respData = err.response?.data
    // 准入拒绝是终态：隐藏表单并提示联系管理员，不自动重试。
    if (respData?.code === 'APP_ACCESS_DENIED') {
      accessDenied.value = true
    } else {
      error.value = respData?.message || err.message || 'Authentication failed'
    }
  } finally {
    submitting.value = false
  }
}

function goBack() {
  router.push('/login')
}
</script>
