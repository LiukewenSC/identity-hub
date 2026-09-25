<template>
  <div class="page-center">
    <div class="card">
      <h1 class="card-title">Mock OIDC Provider</h1>
      <p class="card-subtitle">
        This simulates an external OIDC identity provider.<br />
        Click the button below to authenticate as a test user.
      </p>

      <div v-if="error" class="msg-error">{{ error }}</div>
      <div v-if="success" class="msg-success">{{ success }}</div>

      <div v-if="processing" class="loading-wrap">
        <div class="spinner"></div>
        <span class="loading-text">Processing authentication…</span>
      </div>

      <template v-else-if="!success">
        <div class="form-group">
          <label class="form-label" for="mockUser">Username</label>
          <input
            id="mockUser"
            v-model="mockUsername"
            class="form-input"
            type="text"
            placeholder="admin"
          />
        </div>

        <button class="btn btn-primary" @click="doMockLogin">
          🌐 Simulate OIDC Login as "{{ mockUsername }}"
        </button>

        <div style="margin-top: 16px; text-align: center;">
          <button class="btn btn-ghost" @click="goBack">← Cancel</button>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { mockOidcLogin, finishFirstAuth, fetchResult } from '../api/login.js'
import { getLoginStateId, clearLoginStateId } from '../utils/storage.js'
import { handleCsrdRedirect } from '../utils/csrd.js'

const route = useRoute()
const router = useRouter()

const traceId = route.query.traceId
const enterpriseAuthId = route.query.enterpriseAuthId

const mockUsername = ref('admin')
const error = ref('')
const success = ref('')
const processing = ref(false)

async function doMockLogin() {
  if (!traceId || !enterpriseAuthId) {
    error.value = 'Missing traceId or enterpriseAuthId.'
    return
  }

  processing.value = true
  error.value = ''

  try {
    // 1. Call mock OIDC login endpoint
    // TODO: The backend needs to implement /api/bff/v2.0/public/authenticate/{id}/mock_oidc_login
    await mockOidcLogin(enterpriseAuthId, traceId, mockUsername.value)

    // 2. Finish first auth
    const loginStateId = getLoginStateId()
    if (!loginStateId) {
      error.value = 'Login state lost — please start over.'
      processing.value = false
      return
    }

    const finishRes = await finishFirstAuth(loginStateId, traceId)
    const finishData = finishRes.data?.data || finishRes.data
    const nextStage = finishData?.currentSteps?.stage

    if (nextStage === 'LOGIN_COMPLETE') {
      success.value = 'OIDC authentication successful! Redirecting…'
      const resultRes = await fetchResult(loginStateId)
      const resultData = resultRes.data?.data || resultRes.data
      clearLoginStateId()

      if (resultData.crossSiteRedirectDirective) {
        handleCsrdRedirect(resultData.crossSiteRedirectDirective)
      } else {
        router.push('/loginSuccess')
      }
    } else {
      // Flow continues
      router.push({ path: '/login', query: { loginStateId } })
    }
  } catch (err) {
    console.error('[MockOidcCallback] error:', err)
    error.value = err.response?.data?.message || err.message || 'Mock OIDC login failed'
  } finally {
    processing.value = false
  }
}

function goBack() {
  router.push('/login')
}
</script>
