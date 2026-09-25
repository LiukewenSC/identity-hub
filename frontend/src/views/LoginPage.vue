<template>
  <div class="page-center">
    <div class="card">
      <!-- Loading -->
      <div v-if="loading" class="loading-wrap">
        <div class="spinner"></div>
        <span class="loading-text">{{ loadingText }}</span>
      </div>

      <!-- Error -->
      <div v-else-if="fatalError" style="text-align:center;">
        <p class="msg-error">{{ fatalError }}</p>
        <button class="btn btn-outline" @click="retryInit">Retry</button>
      </div>

      <!-- Stage: WAIT_STEP1_AUTHN — select auth source -->
      <template v-else-if="stage === 'WAIT_STEP1_AUTHN'">
        <h1 class="card-title">Sign In</h1>
        <p class="card-subtitle">
          {{ appName || 'Choose an authentication method' }}
        </p>

        <div v-if="error" class="msg-error">{{ error }}</div>

        <div v-if="authSourcesLoading" class="loading-wrap">
          <div class="spinner"></div>
          <span class="loading-text">Loading auth sources…</span>
        </div>

        <AuthSourceList
          v-else
          :authSources="authSources"
          @select="onSelectAuthSource"
        />
      </template>

      <!-- Stage: WAIT_STEP2_AUTHN — 2FA placeholder -->
      <template v-else-if="stage === 'WAIT_STEP2_AUTHN'">
        <h1 class="card-title">Two-Factor Authentication</h1>
        <p class="card-subtitle">2FA is required but not implemented in this demo.</p>
        <div class="msg-info">This demo does not support Step 2 authentication yet.</div>
      </template>

      <!-- Stage: WAIT_CHANGE_PASSWORD — change password placeholder -->
      <template v-else-if="stage === 'WAIT_CHANGE_PASSWORD'">
        <h1 class="card-title">Change Password</h1>
        <p class="card-subtitle">Password change is required but not implemented in this demo.</p>
        <div class="msg-info">This demo does not support password change yet.</div>
      </template>

      <!-- Stage: LOGIN_COMPLETE — fetching result & redirecting -->
      <template v-else-if="stage === 'LOGIN_COMPLETE'">
        <div class="loading-wrap">
          <div class="spinner"></div>
          <span class="loading-text">Login complete, redirecting…</span>
        </div>
      </template>

      <!-- Stage: FINISHED — session ended -->
      <template v-else-if="stage === 'FINISHED'">
        <h1 class="card-title">Session Ended</h1>
        <p class="card-subtitle">Your session has ended.</p>
        <button class="btn btn-primary" @click="retryInit">Start New Login</button>
      </template>

      <!-- Unknown stage -->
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
import AuthSourceList from '../components/AuthSourceList.vue'
import {
  initPortal, getLoginData, initLoginState, querySteps,
  listFirstAuthns, beginFirstAuth, fetchResult
} from '../api/login.js'
import { saveLoginStateId, getLoginStateId, clearLoginStateId } from '../utils/storage.js'
import { handleCsrdRedirect } from '../utils/csrd.js'

const route = useRoute()
const router = useRouter()

// ── Reactive state ──────────────────────────────────────────────
const loading = ref(true)
const loadingText = ref('Initialising…')
const fatalError = ref('')
const error = ref('')
const stage = ref('')
const appName = ref('')
const loginStateId = ref('')
const authSources = ref([])
const authSourcesLoading = ref(false)

// ── Lifecycle ───────────────────────────────────────────────────
onMounted(() => bootstrap())

async function bootstrap() {
  loading.value = true
  fatalError.value = ''
  error.value = ''
  try {
    // 1. Get CSRF cookie
    loadingText.value = 'Getting CSRF token…'
    await initPortal().catch(() => { /* non-fatal: cookie may already exist */ })

    // 2. Get login data (clientId)
    loadingText.value = 'Loading configuration…'
    const loginDataRes = await getLoginData().catch(() => null)
    if (loginDataRes?.data?.data?.clientId) {
      appName.value = loginDataRes.data.data.clientId
    }

    // 3. Resolve loginStateId: URL param > sessionStorage > init new
    const urlLoginStateId = route.query.loginStateId
    const urlSpCode = route.query.sp_code
    const storedId = getLoginStateId()

    if (urlLoginStateId) {
      loginStateId.value = urlLoginStateId
      saveLoginStateId(urlLoginStateId)
    } else if (storedId) {
      loginStateId.value = storedId
    } else {
      // Init new login state
      loadingText.value = 'Creating login session…'
      const initRes = await initLoginState(urlSpCode || undefined)
      const data = initRes.data?.data || initRes.data
      loginStateId.value = data.loginStateId
      saveLoginStateId(data.loginStateId)

      // Check stage from init response
      if (data.currentSteps) {
        stage.value = data.currentSteps.stage
        appName.value = data.currentSteps.applicationName || appName.value
      }
    }

    // 4. Query current step if we don't already have a stage
    if (!stage.value && loginStateId.value) {
      loadingText.value = 'Querying login state…'
      await refreshStage()
    }

    // 5. React to the stage
    await handleStage()
  } catch (err) {
    console.error('[LoginPage] bootstrap error:', err)
    const msg = err.response?.data?.message || err.message || 'Initialisation failed'
    // If loginStateId is invalid, clear and retry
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
    await loadAuthSources()
  } else if (stage.value === 'LOGIN_COMPLETE') {
    await doFetchResult()
  }
}

// ── Auth Sources ────────────────────────────────────────────────
async function loadAuthSources() {
  authSourcesLoading.value = true
  try {
    const res = await listFirstAuthns(loginStateId.value)
    const data = res.data?.data || res.data
    authSources.value = data.items || []
  } catch (err) {
    error.value = err.response?.data?.message || 'Failed to load auth sources'
  } finally {
    authSourcesLoading.value = false
  }
}

const INLINE_TYPES = new Set([
  'PASSWORD', 'OTP', 'PIN', 'SMS', 'EMAIL_CODE',
  'CERTIFICATE', 'WEBAUTHN', 'TOTP'
])

async function onSelectAuthSource(src) {
  error.value = ''
  try {
    const res = await beginFirstAuth(loginStateId.value, src.enterpriseAuthId)
    const data = res.data?.data || res.data

    if (INLINE_TYPES.has(src.authType)) {
      // INLINE: navigate to password (or other inline) form
      router.push({
        path: '/password',
        query: {
          traceId: data.traceId,
          enterpriseAuthId: src.enterpriseAuthId,
          authType: src.authType
        }
      })
    } else {
      // REDIRECT: external IdP
      if (data.locationURL) {
        window.location.href = data.locationURL
      } else {
        // Fallback for mock OIDC — navigate to mock callback
        router.push({
          path: '/mock-oidc-callback',
          query: {
            traceId: data.traceId,
            enterpriseAuthId: src.enterpriseAuthId
          }
        })
      }
    }
  } catch (err) {
    error.value = err.response?.data?.message || 'Failed to begin authentication'
  }
}

// ── Fetch Result & CSRD Redirect ────────────────────────────────
async function doFetchResult() {
  try {
    const res = await fetchResult(loginStateId.value)
    const data = res.data?.data || res.data
    clearLoginStateId()

    if (data.crossSiteRedirectDirective) {
      handleCsrdRedirect(data.crossSiteRedirectDirective)
    } else {
      // Fallback: navigate to success page
      router.push('/loginSuccess')
    }
  } catch (err) {
    console.error('[LoginPage] fetchResult error:', err)
    error.value = err.response?.data?.message || 'Failed to fetch login result'
    stage.value = '' // show error in a visible state
  }
}

// ── Retry ───────────────────────────────────────────────────────
function retryInit() {
  clearLoginStateId()
  fatalError.value = ''
  stage.value = ''
  bootstrap()
}
</script>
