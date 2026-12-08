import axios from 'axios'

const TOKEN_KEY = 'identity_hub_admin_token'

// 管理 API 客户端：统一加 X-Admin-Token，令牌只存 sessionStorage。
const http = axios.create({
  baseURL: '/api/admin/v1',
  timeout: 15000
})

// 请求拦截器：每次请求都从 sessionStorage 读取最新令牌，避免手动传参。
http.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers['X-Admin-Token'] = token
  }
  return config
})

export function getToken() {
  return sessionStorage.getItem(TOKEN_KEY) || ''
}

export function setToken(token) {
  sessionStorage.setItem(TOKEN_KEY, token)
}

export function clearToken() {
  sessionStorage.removeItem(TOKEN_KEY)
}

// ── 插件目录与认证源 CRUD ─────────────────────────────────────────

export function listPlugins() {
  return http.get('/authentication-plugins')
}

export function listSources() {
  return http.get('/authentication-sources')
}

export function getSource(instanceId) {
  return http.get(`/authentication-sources/${encodeURIComponent(instanceId)}`)
}

export function createSource(payload) {
  return http.post('/authentication-sources', payload)
}

export function updateSource(instanceId, payload) {
  return http.put(`/authentication-sources/${encodeURIComponent(instanceId)}`, payload)
}

export function setSourceEnabled(instanceId, enabled) {
  return http.patch(`/authentication-sources/${encodeURIComponent(instanceId)}/enabled`, { enabled })
}

export function deleteSource(instanceId) {
  return http.delete(`/authentication-sources/${encodeURIComponent(instanceId)}`)
}

// ── 应用插件目录与实例 CRUD ──────────────────────────────────────

export function listApplicationPlugins() {
  return http.get('/application-plugins')
}

export function listApplicationPluginInstances() {
  return http.get('/application-plugin-instances')
}

export function getApplicationPluginInstance(instanceId) {
  return http.get(`/application-plugin-instances/${encodeURIComponent(instanceId)}`)
}

export function createApplicationPluginInstance(payload) {
  return http.post('/application-plugin-instances', payload)
}

export function updateApplicationPluginInstance(instanceId, payload) {
  return http.put(`/application-plugin-instances/${encodeURIComponent(instanceId)}`, payload)
}

export function setApplicationPluginInstanceEnabled(instanceId, enabled) {
  return http.patch(`/application-plugin-instances/${encodeURIComponent(instanceId)}/enabled`, { enabled })
}

export function setApplicationPluginInstanceDefault(instanceId, defaultApplication) {
  return http.patch(`/application-plugin-instances/${encodeURIComponent(instanceId)}/default`, { defaultApplication })
}

export function deleteApplicationPluginInstance(instanceId) {
  return http.delete(`/application-plugin-instances/${encodeURIComponent(instanceId)}`)
}

// ── 通知插件、通知源与默认通知源 ─────────────────────────────────

export function listNotificationPlugins() {
  return http.get('/notification-plugins')
}

export function listNotificationSources() {
  return http.get('/notification-sources')
}

export function getNotificationSource(instanceId) {
  return http.get(`/notification-sources/${encodeURIComponent(instanceId)}`)
}

export function createNotificationSource(payload) {
  return http.post('/notification-sources', payload)
}

export function updateNotificationSource(instanceId, payload) {
  return http.put(`/notification-sources/${encodeURIComponent(instanceId)}`, payload)
}

export function setNotificationSourceEnabled(instanceId, enabled) {
  return http.patch(`/notification-sources/${encodeURIComponent(instanceId)}/enabled`, { enabled })
}

export function deleteNotificationSource(instanceId) {
  return http.delete(`/notification-sources/${encodeURIComponent(instanceId)}`)
}

export function getNotificationSettings() {
  return http.get('/notification-settings')
}

export function setDefaultUserNotificationPlugin(notificationPluginId) {
  return http.put('/notification-settings/default-user-plugin', { notificationPluginId })
}

export function setDefaultSystemNotificationPlugin(notificationPluginId, recipient) {
  return http.put('/notification-settings/default-system-plugin', { notificationPluginId, recipient })
}

export function testNotificationSource(instanceId, payload) {
  return http.post(`/notification-sources/${encodeURIComponent(instanceId)}/test`, payload)
}

export function errorMessage(error) {
  return error?.response?.data?.message || error?.message || '请求失败'
}
