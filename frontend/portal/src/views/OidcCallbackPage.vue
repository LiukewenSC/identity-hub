<template>
  <div class="callback-page">
    <div class="callback-card">
      <h1>登录回调</h1>
      <p v-if="!error">正在完成登录，请稍候…</p>
      <template v-else>
        <p class="callback-error">{{ error }}</p>
        <el-button type="primary" @click="retry">重新登录</el-button>
      </template>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { exchangeCode } from '../api.js'
import { beginLogin, callbackUri, consumeLoginExpectations } from '../auth.js'

const route = useRoute()
const router = useRouter()
const error = ref('')

onMounted(async () => {
  const expectations = consumeLoginExpectations()
  // 授权码位于 URL 查询串（hash 路由之前），hash 路由的 route.query 读不到，须从 location.search 取。
  const searchParams = new URLSearchParams(window.location.search)
  const code = route.query.code || searchParams.get('code')
  const state = route.query.state || searchParams.get('state')
  // 回调 state 必须与发起时保存在浏览器中的值一致，否则拒绝换码。
  if (!code || !expectations.state || state !== expectations.state) {
    error.value = '登录回调校验失败，请重新登录。'
    return
  }
  try {
    await exchangeCode({
      code,
      state,
      expectedState: expectations.state,
      nonce: expectations.nonce,
      redirectUri: callbackUri()
    })
    // 换码成功后清除地址栏中的授权码与 state，避免残留在历史与分享链接中。
    window.history.replaceState({}, '', window.location.pathname + window.location.hash)
    await router.replace(expectations.returnTo || '/')
  } catch {
    error.value = '登录失败，请重新登录。'
  }
})

function retry() {
  beginLogin('/')
}
</script>

<style scoped>
.callback-page {
  display: grid;
  min-height: 100vh;
  place-items: center;
}
.callback-card {
  text-align: center;
}
.callback-error {
  color: var(--el-color-danger);
}
</style>
