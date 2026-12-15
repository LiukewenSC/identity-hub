<template>
  <InstanceDetailShell
    :title="pageTitle"
    :description="description"
    back-text="返回应用实例"
    :facts="overviewFacts"
    :enabled="isCreate ? undefined : instance?.enabled"
    :enabled-disabled="!hasOperation('application-instance', 'enable')"
    :deletable="!isCreate && hasOperation('application-instance', 'delete')"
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
        <ApplicationPluginInstanceForm
          v-if="!loading"
          :plugins="plugins"
          :instance="instance"
          :mode="mode"
          :saving="saving"
          :error="formError"
          @submit="save"
          @cancel="goBack"
          @icon-changed="loadAll"
        />
      </div>
    </div>

    <div v-if="!isCreate && instance" class="admin-card">
      <div class="admin-card-body">
        <h3 class="instance-relation-title">准入与权限系统绑定</h3>
        <p class="admin-hint" style="margin: 0 0 12px">
          该应用的权限系统绑定与准入主体在“应用授权”页面维护。
        </p>
        <el-button @click="goAuthorization">去配置应用授权</el-button>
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
import ApplicationPluginInstanceForm from '../components/ApplicationPluginInstanceForm.vue'
import {
  createApplicationPluginInstance,
  deleteApplicationPluginInstance,
  errorMessage,
  getApplicationPluginInstance,
  listApplicationPlugins,
  setApplicationPluginInstanceEnabled,
  updateApplicationPluginInstance
} from '../api.js'

const route = useRoute()
const router = useRouter()
const isCreate = computed(() => route.name === 'application-instance-new')
const mode = computed(() => (isCreate.value ? 'create' : 'edit'))

const plugins = ref([])
const instance = ref(null)
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const formError = ref('')

const pageTitle = computed(() => (isCreate.value ? '新建应用' : instance.value?.name || '应用实例'))
const description = computed(() =>
  isCreate.value
    ? '选择应用插件并填写接入配置；应用标识创建后不可修改。'
    : '修改应用接入配置；应用标识创建后不可修改。')

const overviewFacts = computed(() => {
  if (isCreate.value || !instance.value) return []
  return [
    { label: '插件', value: instance.value.pluginDisplayName || instance.value.applicationPluginId },
    { label: '应用标识', value: instance.value.applicationPluginInstanceKey || '—' },
    { label: '要求第二步认证', value: instance.value.requireSecondAuth ? '是' : '否' },
    { label: '状态', value: instance.value.enabled ? '启用' : '禁用' }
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
    const pluginResponse = await listApplicationPlugins()
    plugins.value = pluginResponse.data.data || []
    if (isCreate.value) {
      instance.value = null
      return
    }
    const response = await getApplicationPluginInstance(route.params.instanceId)
    instance.value = response.data.data
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      error.value = errorMessage(requestError)
    }
  } finally {
    loading.value = false
  }
}

function goBack() {
  router.push({ name: 'application-instances' })
}

function goAuthorization() {
  if (!instance.value) return
  router.push({
    name: 'authorization-apps',
    query: { appId: instance.value.applicationPluginInstanceId }
  })
}

async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (isCreate.value) {
      await createApplicationPluginInstance(payload)
      ElMessage.success('应用实例已保存')
      await router.push({
        name: 'application-instance-detail',
        params: { instanceId: payload.applicationPluginInstanceId }
      })
    } else {
      await updateApplicationPluginInstance(instance.value.applicationPluginInstanceId, payload)
      ElMessage.success('应用实例已保存')
      await router.push({ name: 'application-instances' })
    }
  } catch (requestError) {
    if (isAuthError(requestError)) return
    formError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function toggle(enabled) {
  if (!instance.value) return
  try {
    await setApplicationPluginInstanceEnabled(instance.value.applicationPluginInstanceId, enabled)
    instance.value.enabled = enabled
    ElMessage.success(enabled ? '应用已启用' : '应用已禁用')
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function remove() {
  if (!instance.value) return
  try {
    await ElMessageBox.confirm(
      `删除应用“${instance.value.name}”？该操作不可恢复。`,
      '删除应用',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteApplicationPluginInstance(instance.value.applicationPluginInstanceId)
    ElMessage.success('应用实例已删除')
    await router.push({ name: 'application-instances' })
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}
</script>

<style scoped>
.instance-relation-title {
  margin: 0 0 8px;
  font-size: 15px;
}
</style>
