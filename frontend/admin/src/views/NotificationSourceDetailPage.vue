<template>
  <InstanceDetailShell
    :title="pageTitle"
    :description="description"
    back-text="返回通知源"
    :facts="overviewFacts"
    :enabled="isCreate ? undefined : source?.enabled"
    :enabled-disabled="enabledSwitchDisabled || !hasOperation('notification-source', 'enable')"
    :enabled-hint="enabledSwitchHint"
    :deletable="!isCreate && hasOperation('notification-source', 'delete')"
    :refreshable="!isCreate"
    :loading="loading"
    :error="error"
    @back="goBack"
    @refresh="loadAll"
    @toggle-enabled="toggle"
    @delete="remove"
  >
    <div class="admin-card">
      <div v-loading="loading" class="admin-card-body">
        <NotificationSourceForm
          v-if="!loading"
          :plugins="plugins"
          :source="source"
          :mode="mode"
          :preset-plugin-id="presetPluginId"
          :saving="saving"
          :error="formError"
          @submit="save"
          @cancel="goBack"
        />
      </div>
    </div>
  </InstanceDetailShell>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { hasOperation } from '../permissions.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import InstanceDetailShell from '../components/common/InstanceDetailShell.vue'
import NotificationSourceForm from '../components/NotificationSourceForm.vue'
import {
  createNotificationSource,
  deleteNotificationSource,
  errorMessage,
  getNotificationSource,
  listNotificationPlugins,
  listNotificationSources,
  setNotificationSourceEnabled,
  updateNotificationSource
} from '../api.js'

const route = useRoute()
const router = useRouter()
const isCreate = computed(() => route.name === 'settings-notification-new')
const mode = computed(() => (isCreate.value ? 'create' : 'edit'))
const presetPluginId = computed(() => (isCreate.value ? String(route.query.pluginId || '') : ''))

const plugins = ref([])
const sources = ref([])
const source = ref(null)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const formError = ref('')

const pageTitle = computed(() => (isCreate.value ? '新建通知源配置' : source.value?.name || '通知源配置'))
const description = computed(() =>
  isCreate.value
    ? '选择通知插件并填写其私有配置；密钥字段只写不回显。'
    : '修改通知源配置；启用状态在页头切换，同一插件同时只能启用一个配置。')

const currentPlugin = computed(() => {
  const pluginId = source.value?.notificationPluginId
  if (!pluginId) return null
  return plugins.value.find((plugin) => plugin.notificationPluginId === pluginId) || null
})

const otherEnabledSource = computed(() => {
  if (!source.value) return null
  return sources.value.find((item) =>
    item.notificationPluginId === source.value.notificationPluginId
    && item.notificationPluginInstanceId !== source.value.notificationPluginInstanceId
    && item.enabled) || null
})

const enabledSwitchDisabled = computed(() =>
  Boolean(source.value && !source.value.enabled && otherEnabledSource.value))
const enabledSwitchHint = computed(() =>
  enabledSwitchDisabled.value ? '请先停用当前配置' : '')

const overviewFacts = computed(() => {
  if (isCreate.value || !source.value) return []
  const categories = (currentPlugin.value?.supportedCategories || [])
    .map((item) => (item === 'USER' ? '用户通知' : item === 'SYSTEM' ? '系统通知' : item))
    .join(' / ') || '—'
  return [
    { label: '通知插件', value: currentPlugin.value?.displayName || source.value.pluginDisplayName || source.value.notificationPluginId },
    { label: '支持类别', value: categories },
    { label: '状态', value: source.value.enabled ? '启用（当前使用）' : '未启用' }
  ]
})

onMounted(loadAll)
watch(() => route.fullPath, (next, previous) => {
  if (next !== previous) loadAll()
})

function isAuthError(requestError) {
  const status = requestError?.response?.status
  return status === 401 || status === 503
}

async function loadAll() {
  loading.value = true
  error.value = ''
  formError.value = ''
  try {
    const [pluginResponse, sourceListResponse] = await Promise.all([
      listNotificationPlugins(),
      listNotificationSources()
    ])
    plugins.value = pluginResponse.data.data || []
    sources.value = sourceListResponse.data.data || []
    if (isCreate.value) {
      source.value = null
      return
    }
    const response = await getNotificationSource(route.params.instanceId)
    source.value = response.data.data
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      error.value = errorMessage(requestError)
    }
  } finally {
    loading.value = false
  }
}

function goBack() {
  router.push({ name: 'settings-notifications' })
}

async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (isCreate.value) {
      await createNotificationSource(payload)
      ElMessage.success('通知源已保存')
      await router.push({
        name: 'settings-notification-detail',
        params: { instanceId: payload.notificationPluginInstanceId }
      })
    } else {
      await updateNotificationSource(source.value.notificationPluginInstanceId, payload)
      ElMessage.success('通知源已保存')
      await router.push({ name: 'settings-notifications' })
    }
  } catch (requestError) {
    if (isAuthError(requestError)) return
    formError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function toggle(enabled) {
  if (!source.value) return
  if (enabled && otherEnabledSource.value) {
    ElMessage.error('请先停用当前配置')
    return
  }
  try {
    await setNotificationSourceEnabled(source.value.notificationPluginInstanceId, enabled)
    ElMessage.success(enabled ? '通知源已启用' : '通知源已禁用')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function remove() {
  if (!source.value) return
  try {
    await ElMessageBox.confirm(
      `删除通知源“${source.value.name}”？该操作不可恢复。`,
      '删除通知源',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteNotificationSource(source.value.notificationPluginInstanceId)
    ElMessage.success('通知源已删除')
    await router.push({ name: 'settings-notifications' })
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}
</script>
