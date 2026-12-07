<template>
  <div>
    <div v-if="error" class="admin-error">{{ error }}</div>

    <div class="admin-toolbar">
      <button class="admin-btn admin-btn-outline" :disabled="loading" @click="loadAll">刷新</button>
      <button class="admin-btn admin-btn-primary" @click="openCreate">新建应用</button>
    </div>

    <div v-if="loading" class="admin-empty">加载中…</div>
    <div v-else-if="instances.length === 0" class="admin-empty">
      还没有配置任何应用实例。
    </div>
    <div v-else class="admin-table-wrap">
      <table class="admin-table">
        <thead>
          <tr>
            <th>名称</th>
            <th>插件</th>
            <th>应用标识</th>
            <th>默认</th>
            <th>状态</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="instance in instances" :key="instance.applicationPluginInstanceId">
            <td>
              <strong>{{ instance.name }}</strong>
              <div class="admin-sub">{{ instance.applicationPluginInstanceId }}</div>
            </td>
            <td>
              {{ instance.pluginDisplayName || instance.applicationPluginId }}
              <div class="admin-sub">
                {{ instance.applicationPluginId }}
                <span v-if="!instance.pluginAvailable" class="admin-warning-inline">插件未加载</span>
              </div>
            </td>
            <td>
              <code>{{ instance.applicationPluginInstanceKey }}</code>
            </td>
            <td>
              <span v-if="instance.defaultApplication" class="admin-badge admin-badge-default">
                默认{{ instance.enabled ? '' : '（已禁用）' }}
              </span>
              <span v-else class="admin-sub">—</span>
            </td>
            <td>
              <span :class="['admin-badge', instance.enabled ? 'admin-badge-on' : 'admin-badge-off']">
                {{ instance.enabled ? '启用' : '禁用' }}
              </span>
            </td>
            <td class="admin-actions">
              <button class="admin-btn admin-btn-small" @click="openEdit(instance)">修改</button>
              <button class="admin-btn admin-btn-small" @click="toggle(instance)">
                {{ instance.enabled ? '禁用' : '启用' }}
              </button>
              <button
                v-if="instance.enabled && !instance.defaultApplication"
                class="admin-btn admin-btn-small"
                @click="setDefault(instance)"
              >
                设为默认
              </button>
              <button class="admin-btn admin-btn-small admin-btn-danger" @click="remove(instance)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="formVisible" class="admin-modal-backdrop" @click.self="closeForm">
      <div class="admin-modal">
        <div class="admin-modal-header">
          <h2>{{ mode === 'create' ? '新建应用' : '修改应用' }}</h2>
          <button class="admin-close" type="button" @click="closeForm">×</button>
        </div>
        <ApplicationPluginInstanceForm
          :plugins="plugins"
          :instance="editingInstance"
          :mode="mode"
          :saving="saving"
          :error="formError"
          @submit="save"
          @cancel="closeForm"
        />
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import ApplicationPluginInstanceForm from './ApplicationPluginInstanceForm.vue'
import {
  createApplicationPluginInstance,
  deleteApplicationPluginInstance,
  errorMessage,
  getApplicationPluginInstance,
  listApplicationPluginInstances,
  listApplicationPlugins,
  setApplicationPluginInstanceDefault,
  setApplicationPluginInstanceEnabled,
  updateApplicationPluginInstance
} from '../api.js'

const emit = defineEmits(['auth-error'])

const plugins = ref([])
const instances = ref([])
const loading = ref(false)
const error = ref('')
const formVisible = ref(false)
const mode = ref('create')
const editingInstance = ref(null)
const saving = ref(false)
const formError = ref('')

onMounted(() => {
  loadAll()
})

// 并行加载应用插件目录和实例列表；401/503 交给管理页壳处理。
async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const [pluginResponse, instanceResponse] = await Promise.all([
      listApplicationPlugins(),
      listApplicationPluginInstances()
    ])
    plugins.value = pluginResponse.data.data || []
    instances.value = instanceResponse.data.data || []
  } catch (requestError) {
    handleApiError(requestError)
  } finally {
    loading.value = false
  }
}

function handleApiError(requestError) {
  const status = requestError?.response?.status
  if (status === 401 || status === 503) {
    emit('auth-error', requestError)
    return true
  }
  error.value = errorMessage(requestError)
  return false
}

function openCreate() {
  mode.value = 'create'
  editingInstance.value = null
  formError.value = ''
  formVisible.value = true
}

// 修改前先取详情，避免列表摘要缺少 configValues/secretStates。
async function openEdit(instance) {
  formError.value = ''
  try {
    const response = await getApplicationPluginInstance(instance.applicationPluginInstanceId)
    editingInstance.value = response.data.data
    mode.value = 'edit'
    formVisible.value = true
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function closeForm() {
  formVisible.value = false
  editingInstance.value = null
  formError.value = ''
}

async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (mode.value === 'create') {
      await createApplicationPluginInstance(payload)
    } else {
      await updateApplicationPluginInstance(editingInstance.value.applicationPluginInstanceId, payload)
    }
    closeForm()
    await loadAll()
  } catch (requestError) {
    if (requestError?.response?.status === 401 || requestError?.response?.status === 503) {
      closeForm()
      handleApiError(requestError)
      return
    }
    formError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function toggle(instance) {
  if (instance.enabled && instance.defaultApplication) {
    const confirmed = window.confirm(
      `“${instance.name}”是当前默认应用。禁用后直接打开登录页会失败，确定继续？`
    )
    if (!confirmed) return
  }
  try {
    await setApplicationPluginInstanceEnabled(instance.applicationPluginInstanceId, !instance.enabled)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function setDefault(instance) {
  if (!window.confirm(`将“${instance.name}”设为默认应用？原默认应用会被取消。`)) return
  try {
    await setApplicationPluginInstanceDefault(instance.applicationPluginInstanceId, true)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function remove(instance) {
  const suffix = instance.defaultApplication
    ? ' 它是当前默认应用，删除后直接打开登录页会失败。'
    : ''
  if (!window.confirm(`删除应用“${instance.name}”？该操作不可恢复。${suffix}`)) return
  try {
    await deleteApplicationPluginInstance(instance.applicationPluginInstanceId)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}
</script>
