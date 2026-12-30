import axios from 'axios'

// 管理 API 客户端：会话 Cookie 凭据（withCredentials），写请求统一补 CSRF 双提交参数。
const http = axios.create({
  baseURL: '/api/admin/v1',
  timeout: 15000,
  withCredentials: true
})

// 从 document.cookie 读取 CSRF 令牌（登录页同一机制下发）。
function csrfToken() {
  const match = document.cookie.match(/(?:^|;\s*)idaas_csrf_token=([^;]+)/)
  return match ? decodeURIComponent(match[1]) : ''
}

// 非安全方法补 __csrf_token 查询参数，与后端 CsrfFilter 的双提交校验对齐。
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
 * 注册 401 全局处理器，由管理端壳层统一触发重新登录。
 *
 * @param {(error: Error) => void} handler 处理器
 */
export function onAuthError(handler) {
  authErrorHandler = handler
}

// 响应拦截器：401 交给壳层统一重新登录，业务视图只关心各自的错误。
http.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error?.response?.status === 401 && authErrorHandler) {
      authErrorHandler(error)
    }
    return Promise.reject(error)
  }
)

// ── 登录会话 ─────────────────────────────────────────────────────

/** 初始化 CSRF Cookie（门户入口端点下发），失败不阻断已登录会话的只读操作。 */
export function initCsrf() {
  return http.get('/api/bff/v2.0/public/portal/user/index', { baseURL: '' })
}

/** 查询当前登录人；无会话返回 401。 */
export function getMe() {
  return http.get('/auth/me')
}

/** 查询当前登录人在内置系统的允许操作集与可见菜单树（无授权时为空集）。 */
export function getMyPermissions() {
  return http.get('/auth/my-permissions')
}

/** 以授权码换取管理端会话。 */
export function exchangeCode(payload) {
  return http.post('/auth/exchange', payload)
}

/** 登出管理端会话。 */
export function logoutAdmin() {
  return http.post('/auth/logout')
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

/** 上传并绑定认证源图标（multipart，字段名 file）。 */
export function uploadAuthenticationSourceIcon(instanceId, file) {
  const formData = new FormData()
  formData.append('file', file)
  return http.post(`/authentication-sources/${encodeURIComponent(instanceId)}/icon`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 清除认证源图标引用。 */
export function clearAuthenticationSourceIcon(instanceId) {
  return http.delete(`/authentication-sources/${encodeURIComponent(instanceId)}`)
}

/** 认证源有效图片取流地址（独立端点按实例解析自定义图或插件默认图；带版本参数时按文件 ID 换版）。 */
export function authenticationSourceIconUrl(src) {
  if (!src?.authenticationPluginInstanceId) return ''
  const base = `/api/admin/v1/authentication-sources/${encodeURIComponent(src.authenticationPluginInstanceId)}/icon`
  return src.iconFileId ? `${base}?v=${src.iconFileId}` : base
}

// ── 应用插件目录与实例 CRUD ──────────────────────────────────────

export function listApplicationPlugins() {
  return http.get('/application-plugins')
}

export function listApplicationPluginInstances() {
  return http.get('/application-plugin-instances')
}

export function listSystemApplicationInstances() {
  return http.get('/system-application-instances')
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

export function deleteApplicationPluginInstance(instanceId) {
  return http.delete(`/application-plugin-instances/${encodeURIComponent(instanceId)}`)
}

export function setApplicationPermissionSystem(instanceId, systemId) {
  return http.patch(`/application-plugin-instances/${encodeURIComponent(instanceId)}/system`, { systemId })
}

/** 上传并绑定应用图标（multipart，字段名 file）。 */
export function uploadApplicationIcon(instanceId, file) {
  const formData = new FormData()
  formData.append('file', file)
  return http.post(`/application-plugin-instances/${encodeURIComponent(instanceId)}/icon`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 清除应用图标引用。 */
export function clearApplicationIcon(instanceId) {
  return http.delete(`/application-plugin-instances/${encodeURIComponent(instanceId)}/icon`)
}

/** 应用有效图片取流地址（独立端点按实例解析自定义图或插件默认图；带版本参数时按文件 ID 换版）。 */
export function applicationIconUrl(instance) {
  if (!instance?.applicationPluginInstanceId) return ''
  const base = `/api/admin/v1/application-plugin-instances/${encodeURIComponent(instance.applicationPluginInstanceId)}/icon`
  return instance.iconFileId ? `${base}?v=${instance.iconFileId}` : base
}

// ── 应用准入授权 ──────────────────────────────────────────────────

export function listApplicationAccessGrants(instanceId) {
  return http.get(`/application-plugin-instances/${encodeURIComponent(instanceId)}/access-grants`)
}

export function addApplicationAccessGrant(instanceId, payload) {
  return http.post(`/application-plugin-instances/${encodeURIComponent(instanceId)}/access-grants`, payload)
}

export function deleteApplicationAccessGrant(instanceId, grantId) {
  return http.delete(`/application-plugin-instances/${encodeURIComponent(instanceId)}/access-grants/${grantId}`)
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

export function unlockUserAutoLock(id) {
  return http.patch(`/users/${id}/auto-lock/unlock`)
}

/** 管理员上传并绑定用户头像（multipart，字段名 file）。 */
export function uploadUserAvatar(id, file) {
  const formData = new FormData()
  formData.append('file', file)
  return http.post(`/users/${id}/avatar`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 用户头像取流地址（仅当用户已设置头像时使用，按文件 ID 换版）。 */
export function userAvatarUrl(user) {
  return user?.avatarFileId ? `/api/admin/v1/users/${user.id}/avatar?v=${user.avatarFileId}` : ''
}

// ── 用户策略 ──────────────────────────────────────────────────────

export function getUserPolicy() {
  return http.get('/user-policy')
}

export function updateUserPolicy(payload) {
  return http.put('/user-policy', payload)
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

// ── 数据字典定义 ──────────────────────────────────────────────────

export function listDictionaryDefinitions(params = {}) {
  return http.get('/dictionary-definitions', { params })
}

export function pageDictionaryDefinitions(params = {}) {
  return http.get('/dictionary-definitions/page', { params })
}

export function createDictionaryDefinition(payload) {
  return http.post('/dictionary-definitions', payload)
}

export function updateDictionaryDefinition(id, payload) {
  return http.put(`/dictionary-definitions/${id}`, payload)
}

export function deleteDictionaryDefinition(id) {
  return http.delete(`/dictionary-definitions/${id}`)
}

export function listRoles(systemId) {
  return http.get(`/permission-systems/${systemId}/roles`)
}

export function getRole(systemId, roleId) {
  return http.get(`/permission-systems/${systemId}/roles/${roleId}`)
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

export function replaceRoleGrants(systemId, roleId, grants) {
  return http.put(`/permission-systems/${systemId}/roles/${roleId}/grants`, { grants })
}

// ── 选择器最小投影（按消费页面功能判定，不走各域完整列表）─────────────────

export function listUserOptions(params = {}) {
  return http.get('/application-access/user-options', { params })
}

export function listDepartmentOptions(params = {}) {
  return http.get('/application-access/department-options', { params })
}

export function listApplicationOptions(params = {}) {
  return http.get('/application-access/application-options', { params })
}

export function listPermissionUserOptions(systemId, params = {}) {
  return http.get(`/permission-systems/${systemId}/selection/users`, { params })
}

export function listPermissionDepartmentOptions(systemId, params = {}) {
  return http.get(`/permission-systems/${systemId}/selection/departments`, { params })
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

// ── 审计查询 ─────────────────────────────────────────────────────

export function listAuditEvents(params) {
  return http.get('/audit/events', { params })
}

export function getAuditEvent(eventId) {
  return http.get(`/audit/events/${eventId}`)
}

export function errorMessage(error) {
  const message = error?.response?.data?.message
  if (message) return message
  const status = error?.response?.status
  if (status >= 500) return '服务暂时不可用，请稍后重试。'
  if (error?.code === 'ECONNABORTED') return '请求超时，请稍后重试。'
  return error?.message || '请求失败'
}
