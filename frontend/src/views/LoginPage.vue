<template>
  <div class="page-center">
    <div class="card">
      <!-- 加载中 -->
      <div v-if="loading" class="loading-wrap">
        <div class="spinner"></div>
        <span class="loading-text">{{ loadingText }}</span>
      </div>

      <!-- 错误提示 -->
      <div v-else-if="fatalError" style="text-align:center;">
        <p class="msg-error">{{ fatalError }}</p>
        <button class="btn btn-outline" @click="retryInit">Retry</button>
      </div>

      <!-- 阶段：WAIT_STEP1_AUTHN，选择认证源 -->
      <template v-else-if="stage === 'WAIT_STEP1_AUTHN'">
        <h1 class="card-title">Sign In</h1>
        <p class="card-subtitle">
          {{ appName || 'Choose an authentication method' }}
        </p>

        <div v-if="error" class="msg-error">{{ error }}</div>

        <div v-if="instancesLoading" class="loading-wrap">
          <div class="spinner"></div>
          <span class="loading-text">Loading authentication plugin instances…</span>
        </div>

        <AuthenticationPluginInstanceList
          v-else
          :instances="instances"
          @select="onSelectInstance"
        />
      </template>

      <!-- 阶段：WAIT_STEP2_AUTHN，二次认证占位 -->
      <template v-else-if="stage === 'WAIT_STEP2_AUTHN'">
        <h1 class="card-title">Two-Factor Authentication</h1>
        <p class="card-subtitle">2FA is required but not implemented in this demo.</p>
        <div class="msg-info">This demo does not support Step 2 authentication yet.</div>
      </template>

      <!-- 阶段：WAIT_CHANGE_PASSWORD，修改密码占位 -->
      <template v-else-if="stage === 'WAIT_CHANGE_PASSWORD'">
        <h1 class="card-title">Change Password</h1>
        <p class="card-subtitle">Password change is required but not implemented in this demo.</p>
        <div class="msg-info">This demo does not support password change yet.</div>
      </template>

      <!-- 阶段：LOGIN_COMPLETE，获取结果并跳转 -->
      <template v-else-if="stage === 'LOGIN_COMPLETE'">
        <div class="loading-wrap">
          <div class="spinner"></div>
          <span class="loading-text">Login complete, redirecting…</span>
        </div>
      </template>

      <!-- 阶段：FINISHED，会话已结束 -->
      <template v-else-if="stage === 'FINISHED'">
        <h1 class="card-title">Session Ended</h1>
        <p class="card-subtitle">Your session has ended.</p>
        <button class="btn btn-primary" @click="retryInit">Start New Login</button>
      </template>

      <!-- 未知阶段 -->
      <template v-else-if="stage">
        <h1 class="card-title">Unknown Stage</h1>
        <p class="card-subtitle">Stage: {{ stage }}</p>
        <div class="msg-info">The login flow returned an unrecognised stage.</div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AuthenticationPluginInstanceList from '../components/AuthenticationPluginInstanceList.vue'
import {
  initPortal, getLoginData, initLoginState, querySteps,
  listFirstAuthns, beginFirstAuth, fetchResult
} from '../api/login.js'
import { saveLoginStateId, getLoginStateId, clearLoginStateId, saveAuthTraceId, clearAuthTraceId } from '../utils/storage.js'
import { handleCsrdRedirect } from '../utils/csrd.js'

const route = useRoute()
const router = useRouter()

// ── 响应式状态 ──────────────────────────────────────────────────
const loading = ref(true)
const loadingText = ref('Initialising…')
const fatalError = ref('')
const error = ref('')
const stage = ref('')
const appName = ref('')
const loginStateId = ref('')
const instances = ref([])
const instancesLoading = ref(false)

// ── 生命周期 ────────────────────────────────────────────────────
onMounted(() => bootstrap())

async function bootstrap() {
  loading.value = true
  fatalError.value = ''
  error.value = ''
  try {
    // 1. 获取 CSRF Cookie
    loadingText.value = 'Getting CSRF token…'
    await initPortal().catch(() => { /* 非致命：Cookie 可能已存在 */ })

    // 2. 获取登录配置（clientId）
    loadingText.value = 'Loading configuration…'
    const loginDataRes = await getLoginData().catch(() => null)
    if (loginDataRes?.data?.data?.clientId) {
      appName.value = loginDataRes.data.data.clientId
    }

    // 3. 解析 loginStateId：URL 参数 > sessionStorage > 新建登录态
    const urlLoginStateId = route.query.loginStateId
    const urlSpCode = route.query.sp_code
    const storedId = getLoginStateId()

    if (urlLoginStateId) {
      loginStateId.value = urlLoginStateId
      saveLoginStateId(urlLoginStateId)
    } else if (storedId) {
      loginStateId.value = storedId
    } else {
      // 新建登录态
      loadingText.value = 'Creating login session…'
      const initRes = await initLoginState(urlSpCode || undefined)
      const data = initRes.data?.data || initRes.data
      loginStateId.value = data.loginStateId
      saveLoginStateId(data.loginStateId)

      // 使用初始化响应中的 stage
      if (data.currentSteps) {
        stage.value = data.currentSteps.stage
        appName.value = data.currentSteps.applicationName || appName.value
      }
    }

    // 4. 尚未取得 stage 时查询当前步骤
    if (!stage.value && loginStateId.value) {
      loadingText.value = 'Querying login state…'
      await refreshStage()
    }

    // 5. 根据 stage 执行对应处理
    await handleStage()
  } catch (err) {
    console.error('[LoginPage] bootstrap error:', err)
    const msg = err.response?.data?.message || err.message || 'Initialisation failed'
    // loginStateId 无效时清理并允许重试
    if (err.response?.status === 400 || err.response?.status === 404) {
      clearLoginStateId()
      fatalError.value = msg + ' — click Retry to start a new session.'
    } else {
      fatalError.value = msg
    }
  } finally {
    loading.value = false
  }
}

async function refreshStage() {
  const res = await querySteps(loginStateId.value)
  const data = res.data?.data || res.data
  if (data.currentSteps) {
    stage.value = data.currentSteps.stage
    appName.value = data.currentSteps.applicationName || appName.value
  }
}

async function handleStage() {
  if (stage.value === 'WAIT_STEP1_AUTHN') {
    await loadInstances()
  } else if (stage.value === 'LOGIN_COMPLETE') {
    await doFetchResult()
  }
}

// ── 认证源 ──────────────────────────────────────────────────────
async function loadInstances() {
  instancesLoading.value = true
  try {
    const res = await listFirstAuthns(loginStateId.value)
    const data = res.data?.data || res.data
    instances.value = data.items || []
  } catch (err) {
    error.value = err.response?.data?.message || 'Failed to load authentication plugin instances'
  } finally {
    instancesLoading.value = false
  }
}

async function onSelectInstance(src) {
  error.value = ''
  clearAuthTraceId()
  try {
    const res = await beginFirstAuth(loginStateId.value, src.authenticationPluginInstanceId)
    const data = res.data?.data || res.data
    // 记录当前标签页发起的 trace，回调页与密码页据此拒绝串流程。
    saveAuthTraceId(data.traceId)

    if (src.authType === 'INLINE') {
      // INLINE：进入密码或其他内联认证表单
      router.push({
        path: '/password',
        query: {
          traceId: data.traceId,
          authenticationPluginInstanceId: src.authenticationPluginInstanceId,
          authType: src.authType
        }
      })
    } else {
      // REDIRECT：跳转外部 IdP
      if (!data.locationURL) {
        throw new Error('Redirect authentication did not return a location URL')
      }
      bindOidcState(data.locationURL)
      bindSamlRelayState(data.locationURL)
      window.location.href = data.locationURL
    }
  } catch (err) {
    error.value = err.response?.data?.message || 'Failed to begin authentication'
  }
}

// 将 OIDC state 绑定到当前浏览器，回调时由后端比对 Cookie。
function bindOidcState(locationUrl) {
  const state = new URL(locationUrl, window.location.origin).searchParams.get('state')
  if (state) {
    document.cookie = `oidc_state=${encodeURIComponent(state)}; Path=/; SameSite=Lax`
  }
}

// 将 SAML RelayState 绑定到当前浏览器，回调时由后端比对 Cookie。
// HTTPS 跨站 POST 需要 SameSite=None; Secure；本地 HTTP 使用 Lax。
function bindSamlRelayState(locationUrl) {
  const relayState = new URL(locationUrl, window.location.origin).searchParams.get('RelayState')
  if (relayState) {
    const attributes = window.location.protocol === 'https:'
      ? '; Path=/; SameSite=None; Secure'
      : '; Path=/; SameSite=Lax'
    document.cookie = `saml_relay_state=${encodeURIComponent(relayState)}${attributes}`
  }
}

// ── 获取结果与 CSRD 跳转 ────────────────────────────────────────
async function doFetchResult() {
  try {
    const res = await fetchResult(loginStateId.value)
    const data = res.data?.data || res.data
    clearLoginStateId()

    if (data.crossSiteRedirectDirective) {
      handleCsrdRedirect(data.crossSiteRedirectDirective)
    } else {
      // 没有 CSRD 时进入成功页
      router.push('/loginSuccess')
    }
  } catch (err) {
    console.error('[LoginPage] fetchResult error:', err)
    error.value = err.response?.data?.message || 'Failed to fetch login result'
    stage.value = '' // show error in a visible state
  }
}

// ── 重试 ────────────────────────────────────────────────────────
function retryInit() {
  clearLoginStateId()
  fatalError.value = ''
  stage.value = ''
  bootstrap()
}
</script>
