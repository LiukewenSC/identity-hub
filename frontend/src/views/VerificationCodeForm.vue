<template>
  <div class="page-center">
    <div class="card">
      <h1 class="card-title">{{ config.title }}</h1>
      <p class="card-subtitle">{{ subtitleText }}</p>

      <div v-if="error" class="msg-error">{{ error }}</div>
      <div v-if="accessDenied" class="msg-error">您没有访问该应用的权限，请联系管理员授权。</div>

      <form v-if="step === 'destination' && !accessDenied" @submit.prevent="onSend">
        <!-- 第二步地址由插件按绑定账号直发，页面不再让用户输入，避免把验证码引向其它地址 -->
        <div v-if="!secondStep" class="form-group">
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
          :disabled="sending || !stageChecked || (!secondStep && !destination)"
        >
          <span v-if="sending" class="spinner" style="width:18px;height:18px;border-width:2px;"></span>
          {{ sending ? '发送中…' : '发送验证码' }}
        </button>
      </form>

      <form v-else-if="!accessDenied" @submit.prevent="onVerify">
        <div class="form-group">
          <label class="form-label" for="code">验证码</label>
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
          {{ verifying ? '验证中…' : '验证并登录' }}
        </button>

        <div style="margin-top: 12px; text-align: center;">
          <button
            type="button"
            class="btn btn-ghost"
            :disabled="sending || resendAfter > 0"
            @click="onResend"
          >
            {{ resendAfter > 0 ? `${resendAfter} 秒后可重发` : '重新发送验证码' }}
          </button>
          <button v-if="!secondStep" type="button" class="btn btn-ghost" @click="changeDestination">
            {{ config.changeLabel }}
          </button>
        </div>
      </form>

      <div style="margin-top: 16px; text-align: center;">
        <button class="btn btn-ghost" @click="goBack">← 返回选择认证方式</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  authenticate, sendVerificationCode, finishFirstAuth, fetchResult,
  finishSecondAuth, querySteps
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
    title: '邮箱验证码登录',
    destinationLabel: '邮箱地址',
    destinationType: 'email',
    destinationPlaceholder: '请输入邮箱地址',
    destinationAutocomplete: 'email',
    sendHint: '输入邮箱地址接收一次性验证码',
    boundSendHint: '验证码将发送到账号绑定的邮箱',
    verifyHint: (value) => `如 ${value} 已注册，验证码已发送。`,
    boundVerifyHint: '请输入发送到绑定邮箱的验证码',
    codePlaceholder: '请输入邮箱验证码',
    changeLabel: '改用其他邮箱',
    mismatchError: '当前邮箱验证页与本标签页已发起的登录流程不匹配。'
  },
  sms: {
    title: '短信验证码登录',
    destinationLabel: '手机号码',
    destinationType: 'tel',
    destinationPlaceholder: '请输入手机号码',
    destinationAutocomplete: 'tel',
    sendHint: '输入手机号码接收一次性验证码',
    boundSendHint: '验证码将发送到账号绑定的手机号码',
    verifyHint: (value) => `如 ${value} 已注册，验证码已发送。`,
    boundVerifyHint: '请输入发送到绑定手机号码的验证码',
    codePlaceholder: '请输入短信验证码',
    changeLabel: '改用其他手机号码',
    mismatchError: '当前短信验证页与本标签页已发起的登录流程不匹配。'
  }
}

const config = CHANNELS[props.channel] || CHANNELS.email
const route = useRoute()
const router = useRouter()

const traceId = route.query.traceId
const authenticationPluginInstanceId = route.query.authenticationPluginInstanceId

const destination = ref('')
const code = ref('')
// 是否处于第二步认证：挂载时查询服务端登录态阶段得到，表单本身不推断步骤。
const secondStep = ref(false)
const stageChecked = ref(false)
const step = ref('destination')
const subtitleText = computed(() => {
  if (step.value === 'destination') {
    return secondStep.value ? config.boundSendHint : config.sendHint
  }
  return secondStep.value ? config.boundVerifyHint : config.verifyHint(destination.value)
})
const error = ref('')
const accessDenied = ref(false)
const sending = ref(false)
const verifying = ref(false)
const resendAfter = ref(0)
let cooldownTimer = null

if (!traceId || !authenticationPluginInstanceId) {
  error.value = '登录状态已失效，请返回重新选择认证方式。'
} else if (traceId !== getAuthTraceId()) {
  error.value = config.mismatchError
}

// 第二步不把地址送到服务端：发码对象只能是插件按预期账号绑定的地址，
// 前端传任何值都会被插件忽略，故此处显式传 null 而不是本地状态里的残留输入。
function targetDestination() {
  return secondStep.value ? null : destination.value.trim()
}

onMounted(async () => {
  try {
    const loginStateId = getLoginStateId()
    if (loginStateId) {
      const res = await querySteps(loginStateId)
      const data = res.data?.data || res.data
      secondStep.value = data.currentSteps?.stage === 'WAIT_STEP2_AUTHN'
    }
  } catch {
    // 查询失败按第一步形态放行渲染，最终判定仍由服务端完成接口给出，不在此吞掉登录态错误。
  } finally {
    stageChecked.value = true
  }
})

async function onSend() {
  if (!validateFlow()) return
  sending.value = true
  error.value = ''
  try {
    const res = await sendVerificationCode({
      traceId,
      destination: targetDestination(),
      authenticationPluginInstanceId
    })
    const payload = res.data?.data || res.data
    step.value = 'code'
    code.value = ''
    startCooldown(Number(payload?.resendAfterSeconds ?? 60))
  } catch (err) {
    error.value = err.response?.data?.message || err.message || '验证码发送失败，请稍后重试。'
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
      destination: targetDestination(),
      authenticationPluginInstanceId
    })
    const payload = res.data?.data || res.data
    code.value = ''
    startCooldown(Number(payload?.resendAfterSeconds ?? 60))
  } catch (err) {
    error.value = err.response?.data?.message || err.message || '验证码重发失败，请稍后重试。'
  } finally {
    sending.value = false
  }
}

async function onVerify() {
  if (!validateFlow()) return
  verifying.value = true
  error.value = ''
  try {
    const values = secondStep.value
      ? { code: code.value.trim() }
      : { destination: destination.value.trim(), code: code.value.trim() }
    const res = await authenticate({
      traceId,
      credential: {
        type: 'verification_code',
        values
      },
      authenticationPluginInstanceId
    })
    const payload = res.data?.data || res.data

    const loginStateId = getLoginStateId()
    if (!loginStateId) {
      error.value = '登录状态已丢失，请重新登录。'
      return
    }

    // 完成接口按步骤分发：第二步轨迹只能由 finish_second_auth 消费，
    // 否则服务端阶段守卫会拒绝且第一步接口会把第二步轨迹误判为不匹配。
    const finishRes = secondStep.value
      ? await finishSecondAuth(loginStateId, traceId)
      : await finishFirstAuth(loginStateId, traceId)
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
    // 只记状态与错误码：err 对象携带请求体（含验证码），禁止整体输出到控制台。
    console.error('[VerificationCodeForm] submit error:', err.response?.status, err.response?.data?.code)
    const respData = err.response?.data
    // 准入拒绝是终态：隐藏表单并提示联系管理员，不自动重试。
    if (respData?.code === 'APP_ACCESS_DENIED') {
      accessDenied.value = true
    } else {
      error.value = respData?.message || err.message || '验证失败，请检查验证码后重试。'
    }
  } finally {
    verifying.value = false
  }
}

function validateFlow() {
  if (!traceId || !authenticationPluginInstanceId) {
    error.value = '登录状态已失效，请返回重新选择认证方式。'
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
