<template>
  <div class="page-center">
    <div class="card">
      <h1 class="card-title">{{ config.title }}</h1>
      <p class="card-subtitle">
        {{ step === 'destination'
          ? config.sendHint
          : config.verifyHint(destination) }}
      </p>

      <div v-if="error" class="msg-error">{{ error }}</div>

      <form v-if="step === 'destination'" @submit.prevent="onSend">
        <div class="form-group">
          <label class="form-label" for="destination">{{ config.destinationLabel }}</label>
          <input
            id="destination"
            v-model="destination"
            class="form-input"
            :type="config.destinationType"
            :placeholder="config.destinationPlaceholder"
            :autocomplete="config.destinationAutocomplete"
            required
          />
        </div>

        <button
          type="submit"
          class="btn btn-primary"
          :disabled="sending || !destination"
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
            :placeholder="config.codePlaceholder"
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
          <button type="button" class="btn btn-ghost" @click="changeDestination">
            {{ config.changeLabel }}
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
  authenticate, sendVerificationCode, finishFirstAuth, fetchResult
} from '../api/login.js'
import {
  getLoginStateId, getAuthTraceId, clearAuthTraceId, clearLoginStateId
} from '../utils/storage.js'
import { handleCsrdRedirect } from '../utils/csrd.js'

const props = defineProps({
  channel: {
    type: String,
    default: 'email'
  }
})

const CHANNELS = {
  email: {
    title: 'Email Verification',
    destinationLabel: 'Email',
    destinationType: 'email',
    destinationPlaceholder: 'Enter your email',
    destinationAutocomplete: 'email',
    sendHint: 'Enter your email to receive a one-time code',
    verifyHint: (value) => `If ${value} is registered, a verification code has been sent.`,
    codePlaceholder: 'Enter the code from your email',
    changeLabel: 'Use a different email',
    mismatchError: 'This email form does not match the authentication trace started in this tab.'
  },
  sms: {
    title: 'SMS Verification',
    destinationLabel: 'Phone number',
    destinationType: 'tel',
    destinationPlaceholder: 'Enter your phone number',
    destinationAutocomplete: 'tel',
    sendHint: 'Enter your phone number to receive a one-time code',
    verifyHint: (value) => `If ${value} is registered, a verification code has been sent.`,
    codePlaceholder: 'Enter the code from your SMS',
    changeLabel: 'Use a different phone number',
    mismatchError: 'This SMS form does not match the authentication trace started in this tab.'
  }
}

const config = CHANNELS[props.channel] || CHANNELS.email
const route = useRoute()
const router = useRouter()

const traceId = route.query.traceId
const authenticationPluginInstanceId = route.query.authenticationPluginInstanceId

const destination = ref('')
const code = ref('')
const step = ref('destination')
const error = ref('')
const sending = ref(false)
const verifying = ref(false)
const resendAfter = ref(0)
let cooldownTimer = null

if (!traceId || !authenticationPluginInstanceId) {
  error.value = 'Missing traceId or authenticationPluginInstanceId — go back and select an authentication plugin instance.'
} else if (traceId !== getAuthTraceId()) {
  error.value = config.mismatchError
}

async function onSend() {
  if (!validateFlow()) return
  sending.value = true
  error.value = ''
  try {
    const res = await sendVerificationCode({
      traceId,
      destination: destination.value.trim(),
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
      destination: destination.value.trim(),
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
    const res = await authenticate({
      traceId,
      credential: {
        type: 'verification_code',
        values: {
          destination: destination.value.trim(),
          code: code.value.trim()
        }
      },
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
    console.error('[VerificationCodeForm] submit error:', err)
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
    error.value = config.mismatchError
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

function changeDestination() {
  step.value = 'destination'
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
