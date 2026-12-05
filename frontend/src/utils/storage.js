// 当前标签页的登录态 ID 存储键。
const LOGIN_STATE_KEY = 'loginStateId'
// 当前标签页发起认证的 traceId 存储键。
const AUTH_TRACE_KEY = 'authTraceId'

// 保存登录态 ID。
export function saveLoginStateId(id) {
  sessionStorage.setItem(LOGIN_STATE_KEY, id)
}

// 读取当前标签页的登录态 ID。
export function getLoginStateId() {
  return sessionStorage.getItem(LOGIN_STATE_KEY)
}

// 清除当前标签页的登录态 ID。
export function clearLoginStateId() {
  sessionStorage.removeItem(LOGIN_STATE_KEY)
}

// 保存当前标签页发起的认证 traceId。
export function saveAuthTraceId(id) {
  sessionStorage.setItem(AUTH_TRACE_KEY, id)
}

// 读取当前标签页发起的认证 traceId。
export function getAuthTraceId() {
  return sessionStorage.getItem(AUTH_TRACE_KEY)
}

// 清除当前标签页的认证 traceId。
export function clearAuthTraceId() {
  sessionStorage.removeItem(AUTH_TRACE_KEY)
}
