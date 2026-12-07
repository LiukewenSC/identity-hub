<template>
  <div class="page-center">
    <div class="card">
      <h1 class="card-title">Email Verification</h1>
      <p class="card-subtitle">
        {{ step === 'email'
          ? 'Enter your email to receive a one-time code'
          : `Enter the code sent to ${email}` }}
      </p>

      <div v-if="error" class="msg-error">{{ error }}</div>

      <form v-if="step === 'email'" @submit.prevent="onSend">
        <div class="form-group">
          <label class="form-label" for="email">Email</label>
          <input
            id="email"
            v-model="email"
            class="form-input"
            type="email"
            placeholder="Enter your email"
            autocomplete="email"
            required
          />
        </div>

        <button
          type="submit"
          class="btn btn-primary"
          :disabled="sending || !email"
        >
          <span v-if="sending" class="spinner" style="width:18px;height:18px;border-width:2px;"></span>
          {{ sending ? 'Sending…' : 'Send Code' }}
        </button>
      </form>

      <form v-else @submit.prevent="onVerify">
        <div class="form-group">
          <label class="form-label" for="code">Verification Code</label>
          <input
            id="code"
            v-model="code"
            class="form-input"
            type="text"
            inputmode="numeric"
            pattern="[0-9]*"
            maxlength="10"
            placeholder="Enter the code from your email"
            autocomplete="one-time-code"
            required
          />
        </div>

        <button
          type="submit"
          class="btn btn-primary"
          :disabled="verifying || code.length < 4"
        >
          <span v-if="verifying" class="spinner" style="width:18px;height:18px;border-width:2px;"></span>
          {{ verifying ? 'Verifying…' : 'Verify & Sign In' }}
        </button>

        <div style="margin-top: 12px; text-align: center;">
          <button
            type="button"
            class="btn btn-ghost"
            :disabled="sending || resendAfter > 0"
            @click="onResend"
          >
            {{ resendAfter > 0 ? `Resend code in ${resendAfter}s` : 'Resend code' }}
          </button>
          <button type="button" class="btn btn-ghost" @click="changeEmail">
            Use a different email
          </button>
        </div>
      </form>

      <div style="margin-top: 16px; text-align: center;">
        <button class="btn btn-ghost" @click="goBack">← Back to authentication plugin instances</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  sendVerificationCode, validateVerificationCode, finishFirstAuth, fetchResult
} from '../api/login.js'
import {
  getLoginStateId, getAuthTraceId, clearAuthTraceId, clearLoginStateId
} from '../utils/storage.js'
import { handleCsrdRedirect } from '../utils/csrd.js'

const route = useRoute()
const router = useRouter()

const traceId = route.query.traceId
const authenticationPluginInstanceId = route.query.authenticationPluginInstanceId

const email = ref('')
const code = ref('')
const step = ref('email')
const error = ref('')
const sending = ref(false)
const verifying = ref(false)
const resendAfter = ref(0)
let cooldownTimer = null

if (!traceId || !authenticationPluginInstanceId) {
  error.value = 'Missing traceId or authenticationPluginInstanceId — go back and select an authentication plugin instance.'
} else if (traceId !== getAuthTraceId()) {
  error.value = 'This email form does not match the authentication trace started in this tab.'
}

async function onSend() {
  if (!validateFlow()) return
  sending.value = true
  error.value = ''
  try {
    const res = await sendVerificationCode({
      traceId,
      email: email.value.trim(),
      authenticationPluginInstanceId
    })
    const payload = res.data?.data || res.data
    if (res.data?.success === false) {
      error.value = res.data.message || 'Failed to send verification code'
      return
    }
    step.value = 'code'
    code.value = ''
    startCooldown(Number(payload?.resendAfterSeconds ?? 60))
  } catch (err) {
    error.value = err.response?.data?.message || err.message || 'Failed to send verification code'
  } finally {
    sending.value = false
  }
}

async function onResend() {
  if (!validateFlow()) return
  sending.value = true
  error.value = ''
  try {
    const res = await sendVerificationCode({
      traceId,
      email: email.value.trim(),
      authenticationPluginInstanceId
    })
    const payload = res.data?.data || res.data
    if (res.data?.success === false) {
      error.value = res.data.message || 'Failed to resend verification code'
      return
    }
    code.value = ''
    startCooldown(Number(payload?.resendAfterSeconds ?? 60))
  } catch (err) {
    error.value = err.response?.data?.message || err.message || 'Failed to resend verification code'
  } finally {
    sending.value = false
  }
}

async function onVerify() {
  if (!validateFlow()) return
  verifying.value = true
  error.value = ''
  try {
    const res = await validateVerificationCode({
      traceId,
      email: email.value.trim(),
      code: code.value.trim(),
      authenticationPluginInstanceId
    })
    const payload = res.data?.data || res.data
    if (res.data?.success === false) {
      error.value = res.data.message || 'Verification failed'
      return
    }

    const loginStateId = getLoginStateId()
    if (!loginStateId) {
      error.value = 'Login state lost — please start over.'
      return
    }

    const finishRes = await finishFirstAuth(loginStateId, traceId)
    const finishData = finishRes.data?.data || finishRes.data
    const nextStage = finishData?.currentSteps?.stage
    clearAuthTraceId()

    if (nextStage === 'LOGIN_COMPLETE') {
      const resultRes = await fetchResult(loginStateId)
      const resultData = resultRes.data?.data || resultRes.data
      clearLoginStateId()

      if (resultData.crossSiteRedirectDirective) {
        handleCsrdRedirect(resultData.crossSiteRedirectDirective)
      } else {
        router.push('/loginSuccess')
      }
    } else {
      router.push({ path: '/login', query: { loginStateId } })
    }
  } catch (err) {
    console.error('[EmailCodeForm] submit error:', err)
    const respData = err.response?.data
    error.value = respData?.message || err.message || 'Verification failed'
  } finally {
    verifying.value = false
  }
}

function validateFlow() {
  if (!traceId || !authenticationPluginInstanceId) {
    error.value = 'Missing traceId or authenticationPluginInstanceId — go back and select an authentication plugin instance.'
    return false
  }
  if (traceId !== getAuthTraceId()) {
    error.value = 'This email form does not match the authentication trace started in this tab.'
    return false
  }
  return true
}

function startCooldown(seconds) {
  if (cooldownTimer) {
    clearInterval(cooldownTimer)
    cooldownTimer = null
  }
  resendAfter.value = Math.max(0, seconds || 0)
  if (resendAfter.value <= 0) return
  cooldownTimer = setInterval(() => {
    resendAfter.value -= 1
    if (resendAfter.value <= 0) {
      clearInterval(cooldownTimer)
      cooldownTimer = null
    }
  }, 1000)
}

function changeEmail() {
  step.value = 'email'
  code.value = ''
  error.value = ''
}

function goBack() {
  router.push('/login')
}

onUnmounted(() => {
  if (cooldownTimer) {
    clearInterval(cooldownTimer)
    cooldownTimer = null
  }
})
</script>
