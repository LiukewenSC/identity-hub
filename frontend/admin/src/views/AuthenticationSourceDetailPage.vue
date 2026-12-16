<template>
  <InstanceDetailShell
    :title="pageTitle"
    :description="description"
    back-text="返回认证源"
    :facts="overviewFacts"
    :enabled="isCreate ? undefined : source?.enabled"
    :enabled-disabled="!hasOperation('authentication-source', 'enable')"
    :deletable="!isCreate && hasOperation('authentication-source', 'delete')"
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
        <AuthenticationSourceForm
          v-if="!loading"
          :plugins="plugins"
          :source="source"
          :mode="mode"
          :saving="saving"
          :error="formError"
          @submit="save"
          @cancel="goBack"
          @icon-changed="loadAll"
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
import AuthenticationSourceForm from '../components/AuthenticationSourceForm.vue'
import {
  createSource,
  deleteSource,
  errorMessage,
  getSource,
  listPlugins,
  setSourceEnabled,
  updateSource
} from '../api.js'

const route = useRoute()
const router = useRouter()
const isCreate = computed(() => route.name === 'authentication-source-new')
const mode = computed(() => (isCreate.value ? 'create' : 'edit'))

const plugins = ref([])
const source = ref(null)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const formError = ref('')

const pageTitle = computed(() => (isCreate.value ? '新建认证源' : source.value?.name || '认证源'))
const description = computed(() =>
  isCreate.value
    ? '选择认证插件并填写其私有配置；密钥字段只写不回显。'
    : '修改认证源基础信息与插件私有配置；密钥字段只写不回显。')

const overviewFacts = computed(() => {
  if (isCreate.value || !source.value) return []
  return [
    { label: '插件', value: source.value.pluginDisplayName || source.value.authenticationPluginId },
    { label: '认证类型', value: source.value.authType || '—' },
    { label: '安全等级', value: source.value.securityLevel ?? '—' },
    { label: '展示排序', value: source.value.displayOrder ?? '—' },
    { label: '本地映射字段', value: source.value.userFieldMapping || '—' },
    { label: '状态', value: source.value.enabled ? '启用' : '禁用' }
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
    const pluginResponse = await listPlugins()
    plugins.value = pluginResponse.data.data || []
    if (isCreate.value) {
      source.value = null
      return
    }
    const response = await getSource(route.params.instanceId)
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
  router.push({ name: 'authentication-sources' })
}

async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (isCreate.value) {
      await createSource(payload)
      ElMessage.success('认证源已保存')
      await router.push({
        name: 'authentication-source-detail',
        params: { instanceId: payload.authenticationPluginInstanceId }
      })
    } else {
      await updateSource(source.value.authenticationPluginInstanceId, payload)
      ElMessage.success('认证源已保存')
      await router.push({ name: 'authentication-sources' })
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
  try {
    await setSourceEnabled(source.value.authenticationPluginInstanceId, enabled)
    source.value.enabled = enabled
    ElMessage.success(enabled ? '认证源已启用' : '认证源已禁用')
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
      `删除认证源“${source.value.name}”？该操作不可恢复。`,
      '删除认证源',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteSource(source.value.authenticationPluginInstanceId)
    ElMessage.success('认证源已删除')
    await router.push({ name: 'authentication-sources' })
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}
</script>
