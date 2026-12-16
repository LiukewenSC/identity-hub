<template>
  <div v-if="checking" class="admin-boot">正在确认登录状态…</div>
  <RouterView v-else-if="isCallback" />
  <AdminShell
    v-else-if="authenticated"
    :operator-name="operatorName"
    @logout="handleLogout"
  />
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterView, useRoute, useRouter } from 'vue-router'
import AdminShell from './components/layout/AdminShell.vue'
import { getMe, getMyPermissions, initCsrf, logoutAdmin, onAuthError } from './api.js'
import { beginLogin } from './auth.js'
import { setMyPermissions } from './permissions.js'

const route = useRoute()
const router = useRouter()
const checking = ref(true)
const authenticated = ref(false)
const operatorName = ref('')
let redirecting = false

const isCallback = computed(() => route.path === '/oidc/callback')

onMounted(async () => {
  onAuthError(handleAuthError)
  // 初始导航完成前 route.path 可能还是默认值，必须等路由就绪再判定回调页，
  // 否则会误触发会话检查与重新登录跳转、与回调页形成循环。
  await router.isReady()
  if (isCallback.value) {
    checking.value = false
    return
  }
  checkSession()
})

// 回调页完成换码并跳回登录前页面后，重新确认会话并进入壳层。
watch(
  () => route.path,
  (path, previousPath) => {
    if (previousPath === '/oidc/callback' && path !== '/oidc/callback') {
      checkSession()
    }
  }
)

async function checkSession() {
  checking.value = true
  try {
    const response = await getMe()
    const me = response.data?.data || {}
    operatorName.value = me.name || me.sub || ''
    // 权限视图加载完成前不打开壳层，避免守卫在未加载状态下放行不可见页面。
    try {
      const permissions = await getMyPermissions()
      setMyPermissions(permissions.data?.data || null)
    } catch {
      setMyPermissions(null)
    }
    // 权限写入后重跑守卫：初始导航时守卫在未加载状态放行，深链可能已停在不可见页面，
    // 必须在进入壳层前replace到守卫裁决的位置（含无菜单时的空状态页）。
    try {
      await router.replace(route.fullPath)
    } catch { /* 重复导航等正常失败不阻断外壳打开 */ }
    authenticated.value = true
    checking.value = false
    // 登录后下发 CSRF Cookie，供后续写请求双提交校验。
    initCsrf().catch(() => { /* 非致命：Cookie 可能已存在 */ })
  } catch {
    authenticated.value = false
    checking.value = false
    if (!isCallback.value) {
      startLogin()
    }
  }
}

function handleAuthError() {
  if (isCallback.value) {
    return
  }
  authenticated.value = false
  startLogin()
}

function startLogin() {
  if (redirecting) {
    return
  }
  redirecting = true
  beginLogin(route.fullPath || '/')
}

async function handleLogout() {
  let redirectUri = null
  try {
    const response = await logoutAdmin()
    redirectUri = response.data?.data?.redirectUri || null
  } catch {
    // 登出请求失败时仍离开已登录界面，避免停留在失效会话页面。
  }
  authenticated.value = false
  operatorName.value = ''
  setMyPermissions(null)
  // 标准登出：整页跳 OP 登出端点终止 IdP 会话，OP 再按登记地址回根路径，不再自动重新登录。
  // 登出地址携带 id_token_hint，属于浏览器导航参数，不得写入日志或控制台。
  // 只允许站内路径或 http/https 跳转，拒绝 javascript: 等协议（回跳地址来自服务端响应）。
  const target = redirectUri && (redirectUri.startsWith('/') || /^https?:\/\//i.test(redirectUri)) ? redirectUri : '/'
  window.location.href = target
}
</script>

<style scoped>
.admin-boot {
  display: grid;
  min-height: 100vh;
  place-items: center;
  color: var(--admin-text-secondary);
}
</style>
