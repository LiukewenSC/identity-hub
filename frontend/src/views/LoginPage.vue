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
        <button class="btn btn-outline" @click="retryInit">重 试</button>
      </div>

      <!-- 阶段：WAIT_STEP1_AUTHN，选择认证源 -->
      <template v-else-if="stage === 'WAIT_STEP1_AUTHN'">
        <h1 class="card-title">登录</h1>
        <p class="card-subtitle">
          {{ appName || '请选择认证方式' }}
        </p>

        <div v-if="error" class="msg-error">{{ error }}</div>

        <div v-if="instancesLoading" class="loading-wrap">
          <div class="spinner"></div>
          <span class="loading-text">正在加载认证方式…</span>
        </div>

        <AuthenticationPluginInstanceList
          v-else
          :instances="instances"
          @select="onSelectInstance"
        />
      </template>

      <!-- 阶段：WAIT_STEP2_AUTHN，二次认证：与第一步同构的认证源列表，只是候选与完成接口不同 -->
      <template v-else-if="stage === 'WAIT_STEP2_AUTHN'">
        <h1 class="card-title">第二步验证</h1>
        <p class="card-subtitle">
          {{ appName || '请选择第二步验证方式' }}
        </p>

        <div v-if="error" class="msg-error">{{ error }}</div>

        <div v-if="instancesLoading" class="loading-wrap">
          <div class="spinner"></div>
          <span class="loading-text">正在加载第二步认证方式…</span>
        </div>

        <template v-else>
          <div v-if="instances.length === 0" class="msg-info">
            当前没有可用的第二步认证方式，请返回上一步改用其他登录方式后重试。
          </div>
          <AuthenticationPluginInstanceList
            v-else
            :instances="instances"
            @select="onSelectSecondInstance"
          />
          <div style="margin-top: 12px; text-align: center;">
            <button type="button" class="btn btn-ghost" @click="undoStep1">← 返回上一步重新登录</button>
          </div>
        </template>
      </template>

      <!-- 阶段：WAIT_CHANGE_PASSWORD，修改密码占位 -->
      <template v-else-if="stage === 'WAIT_CHANGE_PASSWORD'">
        <h1 class="card-title">修改密码</h1>
        <p class="card-subtitle">当前演示环境暂不支持修改密码。</p>
        <div class="msg-info">如需变更密码，请联系管理员重置。</div>
      </template>

      <!-- 阶段：ACCESS_DENIED，准入拒绝终态（不重试、不回跳） -->
      <template v-else-if="stage === 'ACCESS_DENIED'">
        <h1 class="card-title">暂无访问权限</h1>
        <p class="msg-error">您没有访问该应用的权限，请联系管理员授权。</p>
      </template>

      <!-- 阶段：LOGIN_COMPLETE，获取结果并跳转 -->
      <template v-else-if="stage === 'LOGIN_COMPLETE'">
        <div class="loading-wrap">
          <div class="spinner"></div>
          <span class="loading-text">登录成功，正在跳转…</span>
        </div>
      </template>

      <!-- 阶段：FINISHED，会话已结束 -->
      <template v-else-if="stage === 'FINISHED'">
        <h1 class="card-title">会话已结束</h1>
        <p class="card-subtitle">您的会话已结束。</p>
        <button class="btn btn-primary" @click="retryInit">重新登录</button>
      </template>

      <!-- 未知阶段 -->
      <template v-else-if="stage">
        <h1 class="card-title">登录状态异常</h1>
        <p class="card-subtitle">当前阶段：{{ stage }}</p>
        <div class="msg-info">登录流程返回了未识别的阶段，请重新登录。</div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AuthenticationPluginInstanceList from '../components/AuthenticationPluginInstanceList.vue'
import {
  initPortal, querySteps,
  listFirstAuthns, beginFirstAuth, fetchResult,
  listSecondAuthns, beginSecondAuth, undoStep1Authn
} from '../api/login.js'
import { saveLoginStateId, getLoginStateId, clearLoginStateId, saveAuthTraceId, clearAuthTraceId } from '../utils/storage.js'
import { handleCsrdRedirect } from '../utils/csrd.js'

const route = useRoute()
const router = useRouter()

// ── 响应式状态 ──────────────────────────────────────────────────
const loading = ref(true)
const loadingText = ref('正在初始化…')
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
    loadingText.value = '正在建立安全会话…'
    await initPortal().catch(() => { /* 非致命：Cookie 可能已存在 */ })

    // 2. 解析 loginStateId：只能来自应用授权跳转（URL 参数）或本标签页已保存的登录态；
    // 无授权上下文直接打开登录页时拒绝，不创建登录态、不回退默认应用。
    const urlLoginStateId = route.query.loginStateId
    const storedId = getLoginStateId()

    if (urlLoginStateId) {
      loginStateId.value = urlLoginStateId
      saveLoginStateId(urlLoginStateId)
    } else if (storedId) {
      loginStateId.value = storedId
    } else {
      fatalError.value = '请从应用入口进入登录：登录必须由应用发起授权后再进入本页。'
      return
    }

    // 4. 尚未取得 stage 时查询当前步骤
    if (!stage.value && loginStateId.value) {
      loadingText.value = '正在查询登录状态…'
      await refreshStage()
    }

    // 5. 根据 stage 执行对应处理
    await handleStage()
  } catch (err) {
    console.error('[LoginPage] bootstrap error:', err.response?.status, err.response?.data?.code)
    const msg = err.response?.data?.message || err.message || '初始化失败'
    // loginStateId 无效时清理并允许重试
    if (err.response?.status === 400 || err.response?.status === 404) {
      clearLoginStateId()
      fatalError.value = msg + ' —请点击「重试」重新开始。'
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
  } else if (stage.value === 'WAIT_STEP2_AUTHN') {
    await loadSecondInstances()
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
    error.value = err.response?.data?.message || '加载认证方式失败，请稍后重试。'
  } finally {
    instancesLoading.value = false
  }
}

async function loadSecondInstances() {
  instancesLoading.value = true
  try {
    const res = await listSecondAuthns(loginStateId.value)
    const data = res.data?.data || res.data
    instances.value = data.items || []
  } catch (err) {
    error.value = err.response?.data?.message || '加载第二步认证方式失败，请稍后重试。'
  } finally {
    instancesLoading.value = false
  }
}

// 回退第一步：第二步无可用方式（或账号未绑定验证地址）时让用户改选第一步方式，而不是卡死在第二步。
async function undoStep1() {
  error.value = ''
  try {
    await undoStep1Authn(loginStateId.value)
    clearAuthTraceId()
    await refreshStage()
    await handleStage()
  } catch (err) {
    error.value = err.response?.data?.message || '返回上一步失败，请稍后重试。'
  }
}

async function onSelectInstance(src) {
  await beginAuth(src, beginFirstAuth)
}

async function onSelectSecondInstance(src) {
  await beginAuth(src, beginSecondAuth)
}

async function beginAuth(src, beginFn) {
  error.value = ''
  clearAuthTraceId()
  try {
    const res = await beginFn(loginStateId.value, src.authenticationPluginInstanceId)
    const data = res.data?.data || res.data
    // 记录当前标签页发起的 trace，回调页与内联表单页据此拒绝串流程。
    saveAuthTraceId(data.traceId)

    // 入口页由插件决定：密码/邮箱/短信插件分别返回 /password、/email-code、/sms-code。
    if (!data.locationURL) {
      throw new Error('认证未返回跳转地址，请稍后重试。')
    }
    // 跳转地址来自服务端响应：允许绝对 http/https（OIDC/SAML 外跳）或同源站内路径
    // （密码/邮箱/短信内联表单页），拒绝 javascript:/data:、协议相对 //host 等不安全地址。
    if (!isSafeNavigationUrl(data.locationURL)) {
      throw new Error('认证返回了不安全的跳转地址，请稍后重试。')
    }
    if (src.authType === 'REDIRECT') {
      bindOidcState(data.locationURL)
      bindSamlRelayState(data.locationURL)
    }
    window.location.href = data.locationURL
  } catch (err) {
    error.value = err.response?.data?.message || err.message || '发起认证失败，请稍后重试。'
  }
}

function isSafeNavigationUrl(raw) {
  if (typeof raw !== 'string' || !raw) {
    return false
  }
  const absoluteHttp = /^https?:\/\//i.test(raw)
  if (!absoluteHttp && !raw.startsWith('/')) {
    return false
  }
  try {
    const target = new URL(raw, window.location.origin)
    if (target.protocol !== 'http:' && target.protocol !== 'https:') {
      return false
    }
    return absoluteHttp || target.origin === window.location.origin
  } catch {
    return false
  }
}

// 将 OIDC state 绑定到当前浏览器，回调时由后端比对 Cookie。
function bindOidcState(locationUrl) {
  const state = new URL(locationUrl, window.location.origin).searchParams.get('state')
  if (state) {
    // HTTPS 下必须带 Secure（与 SAML RelayState 同型）；本地 HTTP 回退 Lax。
    const attributes = window.location.protocol === 'https:'
      ? '; Path=/; SameSite=Lax; Secure'
      : '; Path=/; SameSite=Lax'
    document.cookie = `oidc_state=${encodeURIComponent(state)}${attributes}`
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
    console.error('[LoginPage] fetchResult error:', err.response?.status, err.response?.data?.code)
    // 准入拒绝是终态：停留在拒绝页，不重试、不回跳（重试只会重复拒绝）。
    if (err.response?.data?.code === 'APP_ACCESS_DENIED') {
      stage.value = 'ACCESS_DENIED'
      return
    }
    error.value = err.response?.data?.message || '获取登录结果失败，请稍后重试。'
    stage.value = '' // show error in a visible state
  }
}

// ── 重试 ────────────────────────────────────────────────────────
function retryInit() {
  // 无授权上下文时刷新也只会重复提示；带 loginStateId 的会话失效时刷新重新走查询。
  window.location.reload()
}
</script>
