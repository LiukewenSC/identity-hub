// 门户端 OIDC 登录跳转工具：发起时保存 state/nonce/登录前页面，回调页据此校验并恢复。
const STATE_KEY = 'ih_portal_oauth_state'
const NONCE_KEY = 'ih_portal_oauth_nonce'
const RETURN_TO_KEY = 'ih_portal_return_to'
const CLIENT_ID = 'identity-hub-portal'

function randomHex(byteLength) {
  const bytes = new Uint8Array(byteLength)
  crypto.getRandomValues(bytes)
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
}

// 回调地址须与登记值完全一致：生产同源用相对值，Vite dev（5175）用绝对值。
export function callbackUri() {
  if (window.location.port === '5175') {
    return 'http://localhost:5175/frontend/portal/#/oidc/callback'
  }
  return '/frontend/portal/#/oidc/callback'
}

// 发起登录：保存校验值与登录前页面后整页跳转授权端点。
export function beginLogin(returnTo) {
  const state = randomHex(16)
  const nonce = randomHex(16)
  sessionStorage.setItem(STATE_KEY, state)
  sessionStorage.setItem(NONCE_KEY, nonce)
  sessionStorage.setItem(RETURN_TO_KEY, returnTo || '/')
  const params = new URLSearchParams({
    client_id: CLIENT_ID,
    redirect_uri: callbackUri(),
    response_type: 'code',
    scope: 'openid profile email',
    state,
    nonce
  })
  window.location.href = `/application/oidc/authorize?${params.toString()}`
}

// 读取并清除发起时保存的校验值（回调页调用，只消费一次）。
export function consumeLoginExpectations() {
  const expectations = {
    state: sessionStorage.getItem(STATE_KEY) || '',
    nonce: sessionStorage.getItem(NONCE_KEY) || '',
    returnTo: sessionStorage.getItem(RETURN_TO_KEY) || '/'
  }
  sessionStorage.removeItem(STATE_KEY)
  sessionStorage.removeItem(NONCE_KEY)
  sessionStorage.removeItem(RETURN_TO_KEY)
  return expectations
}
