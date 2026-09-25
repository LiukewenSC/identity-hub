<template>
  <div class="page-center">
    <div class="card">
      <h1 class="card-title">SP Callback</h1>

      <div v-if="error" class="msg-error">{{ error }}</div>

      <div v-if="loading" class="loading-wrap">
        <div class="spinner"></div>
        <span class="loading-text">{{ loadingText }}</span>
      </div>

      <template v-else-if="userInfo">
        <div class="msg-success">Authentication successful!</div>
        <table class="user-info-table">
          <tr v-for="(val, key) in userInfo" :key="key">
            <td>{{ key }}</td>
            <td>{{ val }}</td>
          </tr>
        </table>
        <div class="divider"></div>
        <div class="btn-group">
          <button class="btn btn-primary" @click="goToSp">Back to SP Home</button>
          <button class="btn btn-outline" @click="doLogout">Logout</button>
        </div>
      </template>

      <template v-else-if="!loading && !error">
        <div class="msg-info">No authorization code found. Please start the login flow from the SP home.</div>
        <button class="btn btn-primary" @click="goToSp">Go to SP Home</button>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { exchangeToken, getUserInfo, logout } from '../api/login.js'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const loadingText = ref('')
const error = ref('')
const userInfo = ref(null)

const SP_USERINFO_KEY = 'sp_userinfo'

onMounted(() => handleCallback())

async function handleCallback() {
  // Try to get code from hash route query first, then from window.location.search
  let code = route.query.code
  let state = route.query.state

  if (!code) {
    const urlParams = new URLSearchParams(window.location.search)
    code = urlParams.get('code')
    state = urlParams.get('state')
  }

  if (!code) return

  // Verify state
  const savedState = sessionStorage.getItem('oauth_state')
  if (savedState && state && savedState !== state) {
    error.value = 'State mismatch — possible CSRF attack. Please retry.'
    return
  }

  const clientId = sessionStorage.getItem('oauth_client_id') || 'demo_app'
  const clientSecret = clientId === 'demo_app_b' ? 'demo_secret_b' : 'demo_secret'

  loading.value = true

  try {
    // 1. Exchange code for token
    loadingText.value = 'Exchanging authorization code…'
    const tokenRes = await exchangeToken({
      code,
      clientId,
      clientSecret,
      redirectUri: '/sp/callback'
    })

    const tokenData = tokenRes.data
    const accessToken = tokenData.access_token

    if (!accessToken) {
      error.value = 'Token exchange failed — no access_token in response.'
      return
    }

    // 2. Fetch user info
    loadingText.value = 'Fetching user info…'
    const userRes = await getUserInfo(accessToken)
    userInfo.value = userRes.data

    // Save to sessionStorage for SpHome
    sessionStorage.setItem(SP_USERINFO_KEY, JSON.stringify(userRes.data))

    // Clean up
    sessionStorage.removeItem('oauth_state')
    sessionStorage.removeItem('oauth_client_id')
  } catch (err) {
    console.error('[SpCallback] error:', err)
    error.value = err.response?.data?.message || err.response?.data?.error_description || err.message || 'Token exchange failed'
  } finally {
    loading.value = false
  }
}

function goToSp() {
  // Navigate to SP home — use static page since it's the real SP entry
  window.location.href = '/sp/index.html'
}

async function doLogout() {
  try {
    await logout()
  } catch { /* ignore */ }
  sessionStorage.removeItem(SP_USERINFO_KEY)
  window.location.href = '/sp/index.html'
}
</script>
