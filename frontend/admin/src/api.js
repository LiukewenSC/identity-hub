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

let authErrorHandler = null

/**
 * 注册 401/503 的全局处理器，由管理端壳层统一回到令牌门禁或禁用提示。
 *
 * @param {(error: Error) => void} handler 处理器
 */
export function onAuthError(handler) {
  authErrorHandler = handler
}

// 响应拦截器：401/503 交给壳层统一处理，业务视图只关心各自的错误。
http.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status
    if ((status === 401 || status === 503) && authErrorHandler) {
      authErrorHandler(error)
    }
    return Promise.reject(error)
  }
)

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

// ── 签名密钥管理 ─────────────────────────────────────────────────

export function listSigningKeys() {
  return http.get('/signing-keys')
}

export function rotateSigningKey(pluginId) {
  return http.post(`/signing-keys/${encodeURIComponent(pluginId)}/rotate`)
}

export function activateSigningKey(pluginId, keyId) {
  return http.post(`/signing-keys/${encodeURIComponent(pluginId)}/${encodeURIComponent(keyId)}/activate`)
}

export function disableSigningKey(pluginId, keyId) {
  return http.post(`/signing-keys/${encodeURIComponent(pluginId)}/${encodeURIComponent(keyId)}/disable`)
}

export function destroySigningKey(pluginId, keyId) {
  return http.delete(`/signing-keys/${encodeURIComponent(pluginId)}/${encodeURIComponent(keyId)}`)
}

export function emergencyRotateSigningKey(pluginId, reason) {
  return http.post(`/signing-keys/${encodeURIComponent(pluginId)}/emergency-rotate`, { reason })
}

// ── 用户管理 ──────────────────────────────────────────────────────

export function listUsers(params = {}, config = {}) {
  return http.get('/users', { ...config, params })
}

export function getUser(id) {
  return http.get(`/users/${id}`)
}

export function createUser(payload) {
  return http.post('/users', payload)
}

export function updateUser(id, payload) {
  return http.put(`/users/${id}`, payload)
}

export function setUserEnabled(id, enabled) {
  return http.patch(`/users/${id}/enabled`, { enabled })
}

export function setUserLocked(id, locked) {
  return http.patch(`/users/${id}/locked`, { locked })
}

export function setUserArchived(id, archived) {
  return http.patch(`/users/${id}/archived`, { archived })
}

export function resetUserPassword(id, password) {
  return http.put(`/users/${id}/password`, { password })
}

export function setUserCredentialEnabled(id, enabled) {
  return http.patch(`/users/${id}/credential-enabled`, { enabled })
}

// ── 组织机构 ──────────────────────────────────────────────────────

export function listDepartmentTree(includeArchived = false) {
  return http.get('/departments/tree', { params: { includeArchived } })
}

export function listDepartments(includeArchived = false) {
  return http.get('/departments', { params: { includeArchived } })
}

export function getDepartment(id) {
  return http.get(`/departments/${id}`)
}

export function createDepartment(payload) {
  return http.post('/departments', payload)
}

export function updateDepartment(id, payload) {
  return http.put(`/departments/${id}`, payload)
}

export function archiveDepartment(id) {
  return http.delete(`/departments/${id}`)
}

// ── 权限系统与角色 ────────────────────────────────────────────────

export function listPermissionSystems() {
  return http.get('/permission-systems')
}

export function getPermissionSystem(systemId) {
  return http.get(`/permission-systems/${systemId}`)
}

export function createPermissionSystem(payload) {
  return http.post('/permission-systems', payload)
}

export function updatePermissionSystem(systemId, payload) {
  return http.put(`/permission-systems/${systemId}`, payload)
}

export function setPermissionSystemEnabled(systemId, enabled) {
  return http.patch(`/permission-systems/${systemId}/enabled`, { enabled })
}

export function deletePermissionSystem(systemId) {
  return http.delete(`/permission-systems/${systemId}`)
}

export function listRoles(systemId) {
  return http.get(`/permission-systems/${systemId}/roles`)
}

export function createRole(systemId, payload) {
  return http.post(`/permission-systems/${systemId}/roles`, payload)
}

export function updateRole(systemId, roleId, payload) {
  return http.put(`/permission-systems/${systemId}/roles/${roleId}`, payload)
}

export function setRoleEnabled(systemId, roleId, enabled) {
  return http.patch(`/permission-systems/${systemId}/roles/${roleId}/enabled`, { enabled })
}

export function deleteRole(systemId, roleId) {
  return http.delete(`/permission-systems/${systemId}/roles/${roleId}`)
}

export function listUserRoles(systemId, userId) {
  return http.get(`/permission-systems/${systemId}/users/${userId}/roles`)
}

export function replaceUserRoles(systemId, userId, roleIds) {
  return http.put(`/permission-systems/${systemId}/users/${userId}/roles`, { roleIds })
}

// ── 功能资源与功能授权 ──────────────────────────────────────────

export function listFunctions(systemId, includeDeleted = false) {
  return http.get(`/permission-systems/${systemId}/functions`, { params: { includeDeleted } })
}

export function createFunction(systemId, payload) {
  return http.post(`/permission-systems/${systemId}/functions`, payload)
}

export function updateFunction(systemId, functionId, payload) {
  return http.put(`/permission-systems/${systemId}/functions/${functionId}`, payload)
}

export function setFunctionEnabled(systemId, functionId, enabled) {
  return http.patch(`/permission-systems/${systemId}/functions/${functionId}/enabled`, { enabled })
}

export function deleteFunction(systemId, functionId) {
  return http.delete(`/permission-systems/${systemId}/functions/${functionId}`)
}

export function listGrants(systemId, params = {}) {
  return http.get(`/permission-systems/${systemId}/grants`, { params })
}

export function addGrant(systemId, payload) {
  return http.post(`/permission-systems/${systemId}/grants`, payload)
}

export function deleteGrant(systemId, grantId) {
  return http.delete(`/permission-systems/${systemId}/grants/${grantId}`)
}

// ── 菜单与授权预览 ──────────────────────────────────────────────

export function listMenuTree(systemId, includeDeleted = false) {
  return http.get(`/permission-systems/${systemId}/menus/tree`, { params: { includeDeleted } })
}

export function createMenu(systemId, payload) {
  return http.post(`/permission-systems/${systemId}/menus`, payload)
}

export function updateMenu(systemId, menuId, payload) {
  return http.put(`/permission-systems/${systemId}/menus/${menuId}`, payload)
}

export function deleteMenu(systemId, menuId) {
  return http.delete(`/permission-systems/${systemId}/menus/${menuId}`)
}

export function previewByUserId(systemId, userId) {
  return http.get(`/permission-systems/${systemId}/preview/users/${userId}`)
}

export function errorMessage(error) {
  const message = error?.response?.data?.message
  if (message) return message
  const status = error?.response?.status
  if (status >= 500) return '服务暂时不可用，请稍后重试。'
  if (error?.code === 'ECONNABORTED') return '请求超时，请稍后重试。'
  return error?.message || '请求失败'
}
