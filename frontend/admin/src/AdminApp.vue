<template>
  <div class="admin-page">
    <header class="admin-header">
      <div>
        <h1>Identity Hub 管理面</h1>
        <p>认证源、应用实例与通知源管理</p>
      </div>
    </header>

    <div v-if="tokenRequired" class="admin-token-card">
      <h2>管理令牌</h2>
      <p>请输入 <code>IDENTITY_HUB_ADMIN_TOKEN</code> 配置的令牌。</p>
      <p v-if="error" class="admin-error">{{ error }}</p>
      <input
        v-model="tokenInput"
        type="password"
        placeholder="X-Admin-Token"
        autocomplete="current-password"
        @keyup.enter="submitToken"
      />
      <button class="admin-btn admin-btn-primary" :disabled="!tokenInput.trim()" @click="submitToken">
        进入
      </button>
      <button class="admin-link" @click="forgetToken">清除已保存令牌</button>
    </div>

    <template v-else>
      <div v-if="error" class="admin-error">{{ error }}</div>
      <div v-if="disabledMessage" class="admin-warning">{{ disabledMessage }}</div>

      <template v-else>
        <nav class="admin-tabs">
          <button
            :class="['admin-tab', activeTab === 'authentication' ? 'admin-tab-active' : '']"
            @click="activeTab = 'authentication'"
          >
            认证源管理
          </button>
          <button
            :class="['admin-tab', activeTab === 'application' ? 'admin-tab-active' : '']"
            @click="activeTab = 'application'"
          >
            应用管理
          </button>
          <button
            :class="['admin-tab', activeTab === 'notification' ? 'admin-tab-active' : '']"
            @click="activeTab = 'notification'"
          >
            通知源管理
          </button>
          <button
            :class="['admin-tab', activeTab === 'users' ? 'admin-tab-active' : '']"
            @click="activeTab = 'users'"
          >
            用户管理
          </button>
          <button
            :class="['admin-tab', activeTab === 'organization' ? 'admin-tab-active' : '']"
            @click="activeTab = 'organization'"
          >
            组织机构
          </button>
        </nav>

        <AuthenticationSourceView
          v-if="activeTab === 'authentication'"
          @auth-error="handleAuthError"
        />
        <ApplicationPluginInstanceView
          v-else-if="activeTab === 'application'"
          @auth-error="handleAuthError"
        />
        <NotificationSourceView
          v-else-if="activeTab === 'notification'"
          @auth-error="handleAuthError"
        />
        <UserManagementView
          v-else-if="activeTab === 'users'"
          @auth-error="handleAuthError"
        />
        <OrganizationView v-else @auth-error="handleAuthError" />
      </template>
    </template>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import ApplicationPluginInstanceView from './components/ApplicationPluginInstanceView.vue'
import AuthenticationSourceView from './components/AuthenticationSourceView.vue'
import NotificationSourceView from './components/NotificationSourceView.vue'
import OrganizationView from './components/OrganizationView.vue'
import UserManagementView from './components/UserManagementView.vue'
import { clearToken, getToken, setToken } from './api.js'

const activeTab = ref('authentication')
const tokenRequired = ref(!getToken())
const tokenInput = ref('')
const error = ref('')
const disabledMessage = ref('')

// 页面启动：有令牌时子视图挂载后自行加载；没有令牌则显示令牌输入卡片。
onMounted(() => {
  if (!getToken()) {
    tokenRequired.value = true
  }
})

// 令牌只存 sessionStorage：刷新页面保留，关闭标签页失效。
function submitToken() {
  const token = tokenInput.value.trim()
  if (!token) return
  setToken(token)
  tokenInput.value = ''
  tokenRequired.value = false
  error.value = ''
  disabledMessage.value = ''
}

function forgetToken() {
  clearToken()
  tokenRequired.value = true
  error.value = ''
  disabledMessage.value = ''
}

// 子视图遇到 401/503 时回到令牌门禁或禁用提示。
function handleAuthError(requestError) {
  const status = requestError?.response?.status
  if (status === 401) {
    clearToken()
    tokenRequired.value = true
    error.value = '管理令牌无效或已过期，请重新输入。'
    return
  }
  if (status === 503) {
    disabledMessage.value = '管理接口未启用：请设置 IDENTITY_HUB_ADMIN_TOKEN 后重启服务。'
  }
}
</script>
