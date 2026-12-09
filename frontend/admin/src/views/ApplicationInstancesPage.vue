<template>
  <div>
    <AdminPageHeader
      title="应用实例"
      description="管理 OAuth2、OIDC 和 SAML 应用接入实例，以及默认应用配置。"
    >
      <template #actions>
        <el-button :loading="loading" @click="loadAll">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
        <el-button type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新建应用</span>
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
      <el-table v-loading="loading" :data="instances" row-key="applicationPluginInstanceId">
        <el-table-column label="名称" min-width="200">
          <template #default="{ row }">
            <div class="admin-primary-cell">
              <span class="admin-primary-text">{{ row.name }}</span>
              <span class="admin-secondary-text">{{ row.applicationPluginInstanceId }}</span>
              <div class="admin-inline-tags">
                <el-tag v-if="row.defaultApplication" type="primary" size="small" round>默认</el-tag>
                <el-tag :type="row.enabled ? 'success' : 'info'" size="small" round>
                  {{ row.enabled ? '启用' : '禁用' }}
                </el-tag>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="插件" min-width="150">
          <template #default="{ row }">
            <div>{{ row.pluginDisplayName || row.applicationPluginId }}</div>
            <div class="admin-secondary-text">
              {{ row.applicationPluginId }}
              <span v-if="!row.pluginAvailable" class="admin-warning-inline">插件未加载</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="应用标识" width="160">
          <template #default="{ row }">
            <code class="org-detail-code">{{ row.applicationPluginInstanceKey }}</code>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="200" fixed="right" align="right">
          <template #default="{ row }">
            <div class="admin-actions">
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button link size="small" @click="toggle(row)">
                {{ row.enabled ? '禁用' : '启用' }}
              </el-button>
              <el-button
                v-if="row.enabled && !row.defaultApplication"
                link
                size="small"
                @click="setDefault(row)"
              >
                设为默认
              </el-button>
              <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <EmptyState
            title="还没有应用实例"
            description="创建第一个应用实例后，SP 才能通过对应协议发起登录。"
          >
            <el-button type="primary" @click="openCreate">新建应用</el-button>
          </EmptyState>
        </template>
      </el-table>
    </div>

    <el-drawer
      v-model="formVisible"
      :title="mode === 'create' ? '新建应用' : '修改应用'"
      size="720px"
      destroy-on-close
      @closed="closeForm"
    >
      <ApplicationPluginInstanceForm
        :plugins="plugins"
        :instance="editingInstance"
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
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import EmptyState from '../components/common/EmptyState.vue'
import ApplicationPluginInstanceForm from '../components/ApplicationPluginInstanceForm.vue'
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

const plugins = ref([])
const instances = ref([])
const loading = ref(false)
const error = ref('')
const formVisible = ref(false)
const mode = ref('create')
const editingInstance = ref(null)
const saving = ref(false)
const formError = ref('')

onMounted(loadAll)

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
  editingInstance.value = null
  formError.value = ''
  formVisible.value = true
}

async function openEdit(instance) {
  formError.value = ''
  try {
    const response = await getApplicationPluginInstance(instance.applicationPluginInstanceId)
    editingInstance.value = response.data.data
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
    formVisible.value = false
    ElMessage.success('应用实例已保存')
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

async function toggle(instance) {
  if (instance.enabled && instance.defaultApplication) {
    try {
      await ElMessageBox.confirm(
        `“${instance.name}”是当前默认应用。禁用后直接打开登录页会失败，确定继续？`,
        '禁用默认应用',
        { type: 'warning', confirmButtonText: '继续禁用', cancelButtonText: '取消' }
      )
    } catch {
      return
    }
  }
  try {
    await setApplicationPluginInstanceEnabled(instance.applicationPluginInstanceId, !instance.enabled)
    ElMessage.success(instance.enabled ? '应用已禁用' : '应用已启用')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function setDefault(instance) {
  try {
    await ElMessageBox.confirm(
      `将“${instance.name}”设为默认应用？原默认应用会被取消。`,
      '设为默认应用',
      { type: 'warning', confirmButtonText: '设为默认', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await setApplicationPluginInstanceDefault(instance.applicationPluginInstanceId, true)
    ElMessage.success('默认应用已更新')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function remove(instance) {
  const suffix = instance.defaultApplication
    ? ' 它是当前默认应用，删除后直接打开登录页会失败。'
    : ''
  try {
    await ElMessageBox.confirm(
      `删除应用“${instance.name}”？该操作不可恢复。${suffix}`,
      '删除应用',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteApplicationPluginInstance(instance.applicationPluginInstanceId)
    ElMessage.success('应用实例已删除')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}
</script>
