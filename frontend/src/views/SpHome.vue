<template>
  <div class="page-center">
    <div class="card">
      <div class="sp-header">
        <div class="sp-logo">SP</div>
        <h1 class="card-title" style="text-align:center;">Demo SP Application</h1>
        <p class="card-subtitle" style="text-align:center;">
          A simulated Service Provider that uses OAuth2/OIDC SSO
        </p>
      </div>

      <div v-if="userInfo" style="margin-bottom: 24px;">
        <div class="msg-success">Logged in as {{ userInfo.preferred_username || userInfo.sub }}</div>
        <table class="user-info-table">
          <tr v-for="(val, key) in userInfo" :key="key">
            <td>{{ key }}</td>
            <td>{{ val }}</td>
          </tr>
        </table>
        <div class="divider"></div>
      </div>

      <div class="btn-group">
        <button v-if="!userInfo" class="btn btn-primary" @click="loginAppA">
          🔐 Login with SSO (App A)
        </button>
        <button v-if="!userInfo" class="btn btn-outline" @click="loginAppB">
          🔗 Login with SSO (App B)
        </button>

        <button v-if="userInfo" class="btn btn-outline" @click="doLogout">
          Logout
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { logout } from '../api/login.js'

const userInfo = ref(null)
const SP_USERINFO_KEY = 'sp_userinfo'

onMounted(() => {
  // Restore user info from sessionStorage
  const stored = sessionStorage.getItem(SP_USERINFO_KEY)
  if (stored) {
    try { userInfo.value = JSON.parse(stored) } catch { /* ignore */ }
  }
})

function generateState() {
  const arr = new Uint8Array(16)
  crypto.getRandomValues(arr)
  return Array.from(arr, b => b.toString(16).padStart(2, '0')).join('')
}

function loginAppA() {
  doOAuthRedirect('demo_app')
}

function loginAppB() {
  doOAuthRedirect('demo_app_b')
}

function doOAuthRedirect(clientId) {
  const state = generateState()
  sessionStorage.setItem('oauth_state', state)
  sessionStorage.setItem('oauth_client_id', clientId)

  const params = new URLSearchParams({
    client_id: clientId,
    redirect_uri: '/sp/callback',
    response_type: 'code',
    state,
    scope: 'openid'
  })
  window.location.href = `/oauth/authorize?${params.toString()}`
}

async function doLogout() {
  try {
    await logout()
  } catch { /* ignore */ }
  sessionStorage.removeItem(SP_USERINFO_KEY)
  userInfo.value = null
}
</script>
