import axios from 'axios'

const http = axios.create({
  timeout: 15000,
  withCredentials: true
})

/**
 * Read idaas_csrf_token from document.cookie
 */
function getCsrfToken() {
  const match = document.cookie.match(/(?:^|;\s*)idaas_csrf_token=([^;]+)/)
  return match ? decodeURIComponent(match[1]) : ''
}

/**
 * Append __csrf_token query parameter to a URL string
 */
function withCsrf(url) {
  const token = getCsrfToken()
  if (!token) return url
  const separator = url.includes('?') ? '&' : '?'
  return `${url}${separator}__csrf_token=${encodeURIComponent(token)}`
}

// ── Portal / Bootstrap ──────────────────────────────────────────

export function initPortal() {
  return http.get('/api/open/v2.0/public/portal/user/index')
}

// ── Login State Machine ─────────────────────────────────────────

export function querySteps(loginStateId) {
  return http.get('/api/open/v2.0/public/login/query_steps', {
    params: { loginStateId }
  })
}

export function listFirstAuthns(loginStateId) {
  return http.get('/api/open/v2.0/public/login/list_first_authns', {
    params: { loginStateId }
  })
}

export function beginFirstAuth(loginStateId, authenticationPluginInstanceId) {
  return http.get('/api/open/v2.0/public/login/begin_first_auth', {
    params: { loginStateId, authenticationPluginInstanceId }
  })
}

export function authenticate({ traceId, credential, authenticationPluginInstanceId }) {
  return http.post(
    withCsrf(`/api/bff/v2.0/public/authenticate/${authenticationPluginInstanceId}/authenticate`),
    { traceId, credential }
  )
}

export function sendVerificationCode({ traceId, destination, authenticationPluginInstanceId }) {
  return http.post(
    withCsrf(`/api/bff/v2.0/public/authenticate/${authenticationPluginInstanceId}/send_verification_code`),
    { traceId, destination }
  )
}

export function finishFirstAuth(loginStateId, traceId) {
  return http.post(
    withCsrf('/api/open/v2.0/public/login/finish_first_auth'),
    { loginStateId, traceId }
  )
}

// 认证源有效图片地址（公开取流端点）；图片由独立端点返回，加载失败不影响列表与选择流程。
export function authenticationSourceIconUrl(src) {
  return src?.authenticationPluginInstanceId
    ? `/api/open/v2.0/public/login/authentication-source-icon/${encodeURIComponent(src.authenticationPluginInstanceId)}`
    : ''
}

export function listSecondAuthns(loginStateId) {
  return http.get('/api/open/v2.0/public/login/list_second_authns', {
    params: { loginStateId }
  })
}

export function beginSecondAuth(loginStateId, authenticationPluginInstanceId) {
  return http.get('/api/open/v2.0/public/login/begin_second_auth', {
    params: { loginStateId, authenticationPluginInstanceId }
  })
}

export function finishSecondAuth(loginStateId, traceId) {
  return http.post(
    withCsrf('/api/open/v2.0/public/login/finish_second_auth'),
    { loginStateId, traceId }
  )
}

export function undoStep1Authn(loginStateId) {
  return http.post(
    withCsrf('/api/open/v2.0/public/login/undo_step1_authn'),
    { loginStateId }
  )
}

export function fetchResult(loginStateId) {
  return http.post(
    withCsrf('/api/open/v2.0/public/login/fetch_result'),
    { loginStateId }
  )
}

// ── Session / Logout ────────────────────────────────────────────

export function logout() {
  return http.get('/api/bff/v2.0/public/portal/user/logout')
}

// ── OAuth2 Token Exchange ───────────────────────────────────────

export function exchangeToken({ code, clientId, clientSecret, redirectUri }) {
  const params = new URLSearchParams()
  params.append('grant_type', 'authorization_code')
  params.append('code', code)
  params.append('client_id', clientId)
  params.append('client_secret', clientSecret)
  params.append('redirect_uri', redirectUri)
  return http.post('/oauth/token', params, {
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' }
  })
}

// ── OIDC UserInfo ───────────────────────────────────────────────

export function getUserInfo(accessToken) {
  return http.get('/oidc/userinfo', {
    headers: { Authorization: `Bearer ${accessToken}` }
  })
}
