<template>
  <div>
    <AdminPageHeader
      title="认证源"
      description="管理密码、OIDC、SAML、邮箱和短信认证源；密钥字段只写不回显。"
    >
      <template #actions>
        <el-button :loading="loading" @click="loadAll">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
        <el-button v-if="hasOperation('authentication-source', 'create')" type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新建认证源</span>
        </el-button>
      </template>
    </AdminPageHeader>

    <el-alert
      v-if="error"
      class="admin-page-alert"
      :title="error"
      type="error"
      :closable="false"
      show-icon
    />

    <div class="admin-card admin-table-card">
      <el-table v-loading="loading" :data="sources" row-key="authenticationPluginInstanceId">
        <el-table-column label="名称" min-width="170">
          <template #default="{ row }">
            <div class="admin-primary-cell">
              <span class="admin-primary-text">{{ row.name }}</span>
              <span class="admin-secondary-text">{{ row.authenticationPluginInstanceId }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="插件" min-width="150">
          <template #default="{ row }">
            <div>{{ row.pluginDisplayName || row.authenticationPluginId }}</div>
            <div class="admin-secondary-text">
              {{ row.authType || '—' }} · 安全 {{ row.securityLevel }} · 排序 {{ row.displayOrder }}
              <span v-if="!row.pluginAvailable" class="admin-warning-inline">插件未加载</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="映射字段" width="120">
          <template #default="{ row }">
            <code class="org-detail-code">{{ row.userFieldMapping }}</code>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'" round>
              {{ row.enabled ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="170" fixed="right" align="right">
          <template #default="{ row }">
            <div class="admin-actions">
              <el-button v-if="hasOperation('authentication-source', 'update')" link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button v-if="hasOperation('authentication-source', 'enable')" link size="small" @click="toggle(row)">
                {{ row.enabled ? '禁用' : '启用' }}
              </el-button>
              <el-button v-if="hasOperation('authentication-source', 'delete')" link type="danger" size="small" @click="remove(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <EmptyState
            title="还没有认证源"
            description="创建第一个认证源后，登录页会按排序展示可选认证方式。"
          >
            <el-button v-if="hasOperation('authentication-source', 'create')" type="primary" @click="openCreate">新建认证源</el-button>
          </EmptyState>
        </template>
      </el-table>
    </div>

    <el-drawer
      v-model="formVisible"
      :title="mode === 'create' ? '新建认证源' : '修改认证源'"
      size="720px"
      destroy-on-close
      @closed="closeForm"
    >
      <AuthenticationSourceForm
        :plugins="plugins"
        :source="editingSource"
        :mode="mode"
        :saving="saving"
        :error="formError"
        @submit="save"
        @cancel="closeForm"
      />
    </el-drawer>
  </div>
</template>

<script setup>
import { hasOperation } from '../permissions.js'
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import EmptyState from '../components/common/EmptyState.vue'
import AuthenticationSourceForm from '../components/AuthenticationSourceForm.vue'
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

const plugins = ref([])
const sources = ref([])
const loading = ref(false)
const error = ref('')
const formVisible = ref(false)
const mode = ref('create')
const editingSource = ref(null)
const saving = ref(false)
const formError = ref('')

onMounted(loadAll)

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const [pluginResponse, sourceResponse] = await Promise.all([listPlugins(), listSources()])
    plugins.value = pluginResponse.data.data || []
    sources.value = sourceResponse.data.data || []
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      error.value = errorMessage(requestError)
    }
  } finally {
    loading.value = false
  }
}

function isAuthError(requestError) {
  const status = requestError?.response?.status
  return status === 401 || status === 503
}

function openCreate() {
  mode.value = 'create'
  editingSource.value = null
  formError.value = ''
  formVisible.value = true
}

async function openEdit(source) {
  formError.value = ''
  try {
    const response = await getSource(source.authenticationPluginInstanceId)
    editingSource.value = response.data.data
    mode.value = 'edit'
    formVisible.value = true
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

function closeForm() {
  formVisible.value = false
  editingSource.value = null
  formError.value = ''
}

async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (mode.value === 'create') {
      await createSource(payload)
    } else {
      await updateSource(editingSource.value.authenticationPluginInstanceId, payload)
    }
    formVisible.value = false
    ElMessage.success('认证源已保存')
    await loadAll()
  } catch (requestError) {
    if (isAuthError(requestError)) {
      formVisible.value = false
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
    ElMessage.success(source.enabled ? '认证源已禁用' : '认证源已启用')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function remove(source) {
  try {
    await ElMessageBox.confirm(
      `删除认证源“${source.name}”？该操作不可恢复。`,
      '删除认证源',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteSource(source.authenticationPluginInstanceId)
    ElMessage.success('认证源已删除')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}
</script>
