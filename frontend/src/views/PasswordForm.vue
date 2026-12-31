<template>
  <div class="page-center">
    <div class="card">
      <h1 class="card-title">账号密码登录</h1>
      <p class="card-subtitle">使用用户名和密码登录</p>

      <div v-if="error" class="msg-error">{{ error }}</div>
      <div v-if="accessDenied" class="msg-error">您没有访问该应用的权限，请联系管理员授权。</div>

      <form v-else @submit.prevent="onSubmit">
        <div class="form-group">
          <label class="form-label" for="username">用户名</label>
          <input
            id="username"
            v-model="username"
            class="form-input"
            type="text"
            placeholder="请输入用户名"
            autocomplete="username"
            required
          />
        </div>

        <div class="form-group">
          <label class="form-label" for="password">密码</label>
          <input
            id="password"
            v-model="password"
            class="form-input"
            type="password"
            placeholder="请输入密码"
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
          {{ submitting ? '登录中…' : '登 录' }}
        </button>
      </form>

      <div style="margin-top: 16px; text-align: center;">
        <button class="btn btn-ghost" @click="goBack">← 返回选择认证方式</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authenticate, fetchLoginCredentialKey, finishFirstAuth, fetchResult } from '../api/login.js'
import { encryptLoginCredential } from '../utils/loginCrypto.js'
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
    error.value = '登录状态已失效，请返回重新选择认证方式。'
    return
  }
  // 只接受当前标签页 begin 阶段创建的 trace，避免串用其他流程的认证轨迹。
  if (traceId !== getAuthTraceId()) {
    error.value = '当前页面与本标签页已发起的登录流程不匹配，请返回重新选择。'
    return
  }

  submitting.value = true
  error.value = ''

  try {
    // 1. 获取服务端 active 公钥，将账号密码与 traceId 整体加密为 iha1 信封后提交。
    // 公钥获取或加密失败时直接阻断，不降级提交明文。
    const keyRes = await fetchLoginCredentialKey()
    const keyInfo = keyRes.data?.data || keyRes.data
    const encryptedCredential = encryptLoginCredential({
      traceId,
      username: username.value,
      password: password.value
    }, keyInfo)
    // 2. 通过统一凭据端点校验密码；失败由 axios 错误路径统一处理。
    await authenticate({
      traceId,
      credential: {
        type: 'password',
        values: {
          encryptedCredential
        }
      },
      authenticationPluginInstanceId
    })

    // 3. 完成第一步认证
    const loginStateId = getLoginStateId()
    if (!loginStateId) {
      error.value = '登录状态已丢失，请重新登录。'
      submitting.value = false
      return
    }

    const finishRes = await finishFirstAuth(loginStateId, traceId)
    const finishData = finishRes.data?.data || finishRes.data
    const nextStage = finishData?.currentSteps?.stage
    // finish 已消费 trace，立即清除当前标签页的临时关联。
    clearAuthTraceId()

    // 4. 处理下一阶段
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
    // 只记状态与错误码：err 对象携带加密请求体，禁止整体输出到控制台。
    console.error('[PasswordForm] submit error:', err.response?.status, err.response?.data?.code)
    const respData = err.response?.data
    // 准入拒绝是终态：隐藏表单并提示联系管理员，不自动重试。
    if (respData?.code === 'APP_ACCESS_DENIED') {
      accessDenied.value = true
    } else if (err.response) {
      error.value = respData?.message || err.message || '登录失败，请检查用户名和密码后重试。'
    } else {
      // 公钥获取或本地加密失败直接阻断提交，不降级明文，也不展示底层技术细节。
      error.value = '登录失败，请稍后重试。'
    }
  } finally {
    submitting.value = false
  }
}

function goBack() {
  router.push('/login')
}
</script>
