<template>
  <!-- OIDC 回调完成页：校验当前标签页流程，完成 finish 并继续回跳 SP。 -->
  <div class="page-center">
    <div class="card">
      <div v-if="loading" class="loading-wrap">
        <div class="spinner"></div>
        <span class="loading-text">{{ loadingText }}</span>
      </div>

      <div v-else-if="error" style="text-align:center;">
        <h1 class="card-title">Authentication Failed</h1>
        <p class="msg-error">{{ error }}</p>
        <button class="btn btn-primary" @click="restart">Start New Login</button>
      </div>

      <div v-else class="loading-wrap">
        <div class="spinner"></div>
        <span class="loading-text">Completing sign in…</span>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { finishFirstAuth, fetchResult, querySteps } from '../api/login.js'
import { saveLoginStateId, getLoginStateId, clearLoginStateId, getAuthTraceId, clearAuthTraceId } from '../utils/storage.js'
import { handleCsrdRedirect } from '../utils/csrd.js'

const route = useRoute()
const router = useRouter()

// 是否展示加载态。
const loading = ref(true)
// 加载过程中展示的提示文案。
const loadingText = ref('Completing authentication…')
// 当前流程的错误提示。
const error = ref('')

onMounted(() => complete())

// 校验回调流程归属，消费 trace 后继续获取结果或回到登录页。
async function complete() {
  const callbackError = route.query.error
  if (callbackError) {
    error.value = mapError(String(callbackError))
    loading.value = false
    return
  }

  const storedLoginStateId = getLoginStateId()
  const loginStateId = route.query.loginStateId || storedLoginStateId
  const traceId = route.query.traceId

  if (!loginStateId || loginStateId !== storedLoginStateId) {
    error.value = 'This callback does not match the login flow started in this tab.'
    loading.value = false
    return
  }
  if (traceId && traceId !== getAuthTraceId()) {
    error.value = 'This callback does not match the authentication trace started in this tab.'
    loading.value = false
    return
  }
  saveLoginStateId(loginStateId)

  try {
    let stage = ''
    if (traceId) {
      loadingText.value = 'Finishing authentication…'
      const finishRes = await finishFirstAuth(loginStateId, traceId)
      const finishData = finishRes.data?.data || finishRes.data
      stage = finishData?.currentSteps?.stage
      clearAuthTraceId()
      await router.replace({ path: '/auth/callback', query: { loginStateId } })
    } else {
      const stepsRes = await querySteps(loginStateId)
      const stepsData = stepsRes.data?.data || stepsRes.data
      stage = stepsData?.currentSteps?.stage
    }

    if (stage === 'LOGIN_COMPLETE') {
      await fetchAndRedirect(loginStateId)
    } else {
      await router.push({ path: '/login', query: { loginStateId } })
    }
  } catch (err) {
    console.error('[AuthCallback] completion error:', err)
    error.value = err.response?.data?.message || err.message || 'Authentication failed'
  } finally {
    loading.value = false
  }
}

// 获取最终 CSRD 并执行跨站跳转，没有 CSRD 时进入成功页。
async function fetchAndRedirect(loginStateId) {
  loadingText.value = 'Login complete, redirecting…'
  const resultRes = await fetchResult(loginStateId)
  const resultData = resultRes.data?.data || resultRes.data
  clearLoginStateId()
  if (resultData.crossSiteRedirectDirective) {
    handleCsrdRedirect(resultData.crossSiteRedirectDirective)
  } else {
    await router.push('/loginSuccess')
  }
}

// 将后端错误码映射为可读提示，不展示协议敏感材料。
function mapError(code) {
  const messages = {
    OIDC_INVALID_STATE: 'The OIDC callback expired or was already used. Please start again.',
    OIDC_INVALID_ID_TOKEN: 'The OIDC identity token could not be verified.',
    OIDC_TOKEN_EXCHANGE_FAILED: 'The OIDC authorization code could not be exchanged.',
    INVALID_PROTOCOL_STATE: 'The authentication callback expired or was already used. Please start again.',
    AUTHENTICATION_FAILED: 'Authentication was cancelled or failed.'
  }
  return messages[code] || 'Authentication failed. Please start again.'
}

// 清理当前标签页流程并回到认证源列表。
function restart() {
  clearLoginStateId()
  clearAuthTraceId()
  router.push('/login')
}
</script>
