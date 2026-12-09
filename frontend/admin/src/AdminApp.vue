<template>
  <AdminAuthGate
    v-if="tokenRequired"
    :error="authError"
    :disabled-message="disabledMessage"
    @submit="submitToken"
    @forget="forgetToken"
  />
  <AdminShell v-else @logout="forgetToken" />
</template>

<script setup>
import { onMounted, ref } from 'vue'
import AdminAuthGate from './components/layout/AdminAuthGate.vue'
import AdminShell from './components/layout/AdminShell.vue'
import { clearToken, getToken, onAuthError, setToken } from './api.js'

const tokenRequired = ref(!getToken())
const authError = ref('')
const disabledMessage = ref('')

onMounted(() => {
  onAuthError(handleAuthError)
})

// 令牌只存 sessionStorage：刷新保留，关闭标签页失效。
function submitToken(token) {
  setToken(token)
  tokenRequired.value = false
  authError.value = ''
  disabledMessage.value = ''
}

function forgetToken() {
  clearToken()
  tokenRequired.value = true
  authError.value = ''
  disabledMessage.value = ''
}

// 401 清空令牌并回到门禁；503 提示管理接口未启用，同时不展示业务数据。
function handleAuthError(requestError) {
  clearToken()
  tokenRequired.value = true
  const status = requestError?.response?.status
  if (status === 401) {
    authError.value = '管理令牌无效或已过期，请重新输入。'
    disabledMessage.value = ''
    return
  }
  if (status === 503) {
    authError.value = ''
    disabledMessage.value = '管理接口未启用：请设置 IDENTITY_HUB_ADMIN_TOKEN 后重启服务。'
  }
}
</script>
