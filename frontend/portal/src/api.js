import axios from 'axios'

// 门户 API 客户端：会话 Cookie 凭据（withCredentials），写请求统一补 CSRF 双提交参数。
const http = axios.create({
  baseURL: '/api/portal/v1',
  timeout: 15000,
  withCredentials: true
})

// 从 document.cookie 读取 CSRF 令牌（与登录页同一机制下发）。
function csrfToken() {
  const match = document.cookie.match(/(?:^|;\s*)idaas_csrf_token=([^;]+)/)
  return match ? decodeURIComponent(match[1]) : ''
}

http.interceptors.request.use((config) => {
  const method = (config.method || 'get').toLowerCase()
  if (method !== 'get' && method !== 'head' && method !== 'options') {
    const token = csrfToken()
    if (token) {
      config.params = { ...(config.params || {}), __csrf_token: token }
    }
  }
  return config
})

let authErrorHandler = null

/**
 * 注册 401 全局处理器，由门户壳层统一触发重新登录。
 *
 * @param {(error: Error) => void} handler 处理器
 */
export function onAuthError(handler) {
  authErrorHandler = handler
}

http.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error?.response?.status === 401 && authErrorHandler) {
      authErrorHandler(error)
    }
    return Promise.reject(error)
  }
)

/** 初始化 CSRF Cookie（门户入口端点下发）。 */
export function initCsrf() {
  return http.get('/api/bff/v2.0/public/portal/user/index', { baseURL: '' })
}

/** 查询当前登录人；无会话返回 401。 */
export function getMe() {
  return http.get('/auth/me')
}

/** 以授权码换取门户会话。 */
export function exchangeCode(payload) {
  return http.post('/auth/exchange', payload)
}

/** 登出门户会话。 */
export function logoutPortal() {
  return http.post('/auth/logout')
}

/** 自助设密/改密：走内核门户端点，凭门户端内会话 Cookie 确定归属用户。 */
export function setPortalPassword(payload) {
  return http.post('/api/bff/v2.0/public/portal/user/password', payload, { baseURL: '' })
}

/** 门户应用列表（含 launchable 可启动标记；启动目标由服务端解析，不在本端拼装）。 */
export function listApplications() {
  return http.get('/applications')
}

/** 上传并更换当前登录人头像（multipart，字段名 file）。 */
export function uploadMyAvatar(file) {
  const formData = new FormData()
  formData.append('file', file)
  return http.post('/users/me/avatar', formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 当前登录人头像取流地址（经业务端点鉴权，按文件 ID 换版以便缓存失效）。 */
export function myAvatarUrl(avatarFileId) {
  return avatarFileId ? `/api/portal/v1/users/me/avatar?v=${avatarFileId}` : ''
}

/** 应用有效图片取流地址（独立端点按实例解析自定义图或插件默认图，ETag 协商缓存）。 */
export function applicationIconUrl(app) {
  return app?.applicationPluginInstanceId
    ? `/api/portal/v1/applications/${encodeURIComponent(app.applicationPluginInstanceId)}/icon`
    : ''
}

export function errorMessage(error) {
  return error?.response?.data?.message || error?.message || '请求失败'
}
