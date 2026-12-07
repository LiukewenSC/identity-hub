<template>
  <div>
    <div v-if="error" class="admin-error">{{ error }}</div>

    <div class="admin-toolbar">
      <button class="admin-btn admin-btn-outline" :disabled="loading" @click="loadAll">刷新</button>
      <button class="admin-btn admin-btn-primary" @click="openCreate">新建认证源</button>
    </div>

    <div v-if="loading" class="admin-empty">加载中…</div>
    <div v-else-if="sources.length === 0" class="admin-empty">
      还没有配置任何认证源。
    </div>
    <div v-else class="admin-table-wrap">
      <table class="admin-table">
        <thead>
          <tr>
            <th>名称</th>
            <th>插件</th>
            <th>映射字段</th>
            <th>安全等级</th>
            <th>排序</th>
            <th>状态</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="source in sources" :key="source.authenticationPluginInstanceId">
            <td>
              <strong>{{ source.name }}</strong>
              <div class="admin-sub">{{ source.authenticationPluginInstanceId }}</div>
            </td>
            <td>
              {{ source.pluginDisplayName || source.authenticationPluginId }}
              <div class="admin-sub">
                {{ source.authType || '—' }}
                <span v-if="!source.pluginAvailable" class="admin-warning-inline">插件未加载</span>
              </div>
            </td>
            <td>{{ source.userFieldMapping }}</td>
            <td>{{ source.securityLevel }}</td>
            <td>{{ source.displayOrder }}</td>
            <td>
              <span :class="['admin-badge', source.enabled ? 'admin-badge-on' : 'admin-badge-off']">
                {{ source.enabled ? '启用' : '禁用' }}
              </span>
            </td>
            <td class="admin-actions">
              <button class="admin-btn admin-btn-small" @click="openEdit(source)">修改</button>
              <button class="admin-btn admin-btn-small" @click="toggle(source)">
                {{ source.enabled ? '禁用' : '启用' }}
              </button>
              <button class="admin-btn admin-btn-small admin-btn-danger" @click="remove(source)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div v-if="formVisible" class="admin-modal-backdrop" @click.self="closeForm">
      <div class="admin-modal">
        <div class="admin-modal-header">
          <h2>{{ mode === 'create' ? '新建认证源' : '修改认证源' }}</h2>
          <button class="admin-close" type="button" @click="closeForm">×</button>
        </div>
        <AuthenticationSourceForm
          :plugins="plugins"
          :source="editingSource"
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
import AuthenticationSourceForm from './AuthenticationSourceForm.vue'
import {
  createSource,
  deleteSource,
  errorMessage,
  getSource,
  listPlugins,
  listSources,
  setSourceEnabled,
  updateSource
} from '../api.js'

const emit = defineEmits(['auth-error'])

const plugins = ref([])
const sources = ref([])
const loading = ref(false)
const error = ref('')
const formVisible = ref(false)
const mode = ref('create')
const editingSource = ref(null)
const saving = ref(false)
const formError = ref('')

onMounted(() => {
  loadAll()
})

// 并行加载插件目录和认证源列表；401/503 交给管理页壳处理。
async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const [pluginResponse, sourceResponse] = await Promise.all([listPlugins(), listSources()])
    plugins.value = pluginResponse.data.data || []
    sources.value = sourceResponse.data.data || []
  } catch (requestError) {
    handleApiError(requestError)
  } finally {
    loading.value = false
  }
}

// 401 清空令牌并回到令牌门禁；503 回到禁用提示；其余错误留在本视图。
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
  editingSource.value = null
  formError.value = ''
  formVisible.value = true
}

// 修改前先取详情，避免列表摘要缺少 configValues/secretStates。
async function openEdit(source) {
  formError.value = ''
  try {
    const response = await getSource(source.authenticationPluginInstanceId)
    editingSource.value = response.data.data
    mode.value = 'edit'
    formVisible.value = true
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function closeForm() {
  formVisible.value = false
  editingSource.value = null
  formError.value = ''
}

// 创建走 POST，修改走 PUT；保存成功后关闭弹窗并刷新列表。
async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (mode.value === 'create') {
      await createSource(payload)
    } else {
      await updateSource(editingSource.value.authenticationPluginInstanceId, payload)
    }
    closeForm()
    await loadAll()
  } catch (requestError) {
    // 400 留给弹窗展示字段级错误；401/503 关闭弹窗回到令牌/禁用提示。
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

async function toggle(source) {
  try {
    await setSourceEnabled(source.authenticationPluginInstanceId, !source.enabled)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function remove(source) {
  if (!window.confirm(`删除认证源“${source.name}”？该操作不可恢复。`)) return
  try {
    await deleteSource(source.authenticationPluginInstanceId)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}
</script>
