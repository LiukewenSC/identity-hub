<template>
  <div v-if="checking" class="portal-boot">正在确认登录状态…</div>
  <RouterView v-else-if="isCallback" />
  <div v-else-if="authenticated" class="portal-shell">
    <header class="portal-header">
      <div class="portal-brand">Identity Hub 用户门户</div>
      <nav class="portal-nav">
        <RouterLink to="/">应用列表</RouterLink>
        <RouterLink to="/profile">个人信息</RouterLink>
        <RouterLink to="/password">设置密码</RouterLink>
      </nav>
      <div class="portal-user">
        <img
          v-if="avatarFileId"
          :src="myAvatarUrl(avatarFileId)"
          alt="头像"
          class="portal-avatar"
        />
        <span v-if="operatorName">{{ operatorName }}</span>
        <el-button text @click="handleLogout">退出</el-button>
      </div>
    </header>
    <main class="portal-content">
      <RouterView />
    </main>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import { getMe, initCsrf, logoutPortal, myAvatarUrl, onAuthError } from './api.js'
import { beginLogin } from './auth.js'

const route = useRoute()
const router = useRouter()
const checking = ref(true)
const authenticated = ref(false)
const operatorName = ref('')
const avatarFileId = ref(null)
let redirecting = false

const isCallback = computed(() => route.path === '/oidc/callback')

onMounted(async () => {
  onAuthError(handleAuthError)
  // 个人信息页更换头像后同步顶栏头像，避免显示旧头像直至重新登录。
  window.addEventListener('portal-avatar-changed', handleAvatarChanged)
  // 初始导航完成前 route.path 可能还是默认值，必须等路由就绪再判定回调页，
  // 否则会误触发会话检查与重新登录跳转、与回调页形成循环。
  await router.isReady()
  if (isCallback.value) {
    checking.value = false
    return
  }
  checkSession()
})

onBeforeUnmount(() => {
  window.removeEventListener('portal-avatar-changed', handleAvatarChanged)
})

function handleAvatarChanged(event) {
  avatarFileId.value = event.detail?.avatarFileId || null
}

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
    avatarFileId.value = me.avatarFileId || null
    authenticated.value = true
    checking.value = false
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
    const response = await logoutPortal()
    redirectUri = response.data?.data?.redirectUri || null
  } catch {
    // 登出请求失败时仍离开已登录界面，避免停留在失效会话页面。
  }
  authenticated.value = false
  operatorName.value = ''
  avatarFileId.value = null
  // 标准登出：整页跳 OP 登出端点终止 IdP 会话，OP 再按登记地址回根路径，不再自动重新登录。
  // 登出地址携带 id_token_hint，属于浏览器导航参数，不得写入日志或控制台。
  window.location.href = redirectUri || '/'
}
</script>

<style scoped>
.portal-boot {
  display: grid;
  min-height: 100vh;
  place-items: center;
  color: #606266;
}
.portal-shell {
  min-height: 100vh;
  background: #f5f7fa;
}
.portal-header {
  display: flex;
  align-items: center;
  gap: 24px;
  padding: 12px 24px;
  background: #fff;
  border-bottom: 1px solid #e4e7ed;
}
.portal-brand {
  font-weight: 600;
}
.portal-nav {
  display: flex;
  gap: 16px;
}
.portal-nav a {
  color: #606266;
  text-decoration: none;
}
.portal-nav a.router-link-active {
  color: #409eff;
}
.portal-user {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}
.portal-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  object-fit: cover;
}
.portal-content {
  max-width: 960px;
  margin: 0 auto;
  padding: 24px;
}
</style>
