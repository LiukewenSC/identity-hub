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

    <div class="instance-list-toolbar">
      <el-input
        v-model="keyword"
        clearable
        placeholder="搜索名称 / 实例 ID / 插件"
        style="width: 280px"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-select v-model="pluginFilter" placeholder="全部插件" style="width: 200px">
        <el-option label="全部插件" value="all" />
        <el-option
          v-for="plugin in plugins"
          :key="plugin.authenticationPluginId"
          :label="plugin.displayName || plugin.authenticationPluginId"
          :value="plugin.authenticationPluginId"
        />
      </el-select>
      <el-select v-model="statusFilter" placeholder="全部状态" style="width: 140px">
        <el-option label="全部状态" value="all" />
        <el-option label="启用" value="enabled" />
        <el-option label="禁用" value="disabled" />
      </el-select>
      <span class="admin-secondary-text">共 {{ filteredSources.length }} 个</span>
      <span style="flex: 1" />
      <el-segmented
        :model-value="instanceViewMode"
        :options="viewModeOptions"
        @change="setInstanceViewMode"
      />
    </div>

    <div v-loading="loading">
      <div v-if="instanceViewMode === 'list' && filteredSources.length" class="admin-card admin-table-card">
        <el-table :data="filteredSources" row-key="authenticationPluginInstanceId">
          <el-table-column label="名称" min-width="140">
            <template #default="{ row }">
              <div class="admin-primary-cell">
                <span class="instance-name-cell">
                  <img
                    v-if="!iconFailed(row)"
                    :src="authenticationSourceIconUrl(row)"
                    :alt="row.name"
                    class="instance-list-icon"
                    @error="markIconFailed(row)"
                  />
                  <span class="admin-primary-text">{{ row.name }}</span>
                </span>
                <span class="admin-secondary-text instance-id-text">{{ row.authenticationPluginInstanceId }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="插件" min-width="140">
            <template #default="{ row }">
              <div>{{ row.pluginDisplayName || row.authenticationPluginId }}</div>
              <div class="admin-secondary-text">
                {{ row.authType || '—' }} · 安全 {{ row.securityLevel }} · 排序 {{ row.displayOrder }}
                <span v-if="warningFor(row)" class="admin-warning-inline">{{ warningFor(row) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="映射字段" width="100">
            <template #default="{ row }">
              <code class="org-detail-code">{{ row.userFieldMapping }}</code>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="105">
            <template #default="{ row }">
              <el-switch :model-value="row.enabled" :disabled="!hasOperation('authentication-source', 'enable')" @change="(enabled) => toggle(row, enabled)" />
              <span class="admin-secondary-text" style="margin-left: 8px">{{ row.enabled ? '启用' : '禁用' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="140" fixed="right" align="right">
            <template #default="{ row }">
              <div class="admin-actions">
                <el-button link type="primary" size="small" @click="openDetail(row)">进入配置</el-button>
                <el-dropdown trigger="click" @command="(command) => handleRowCommand(command, row)">
                  <el-button link size="small">
                    更多
                    <el-icon><ArrowDown /></el-icon>
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item v-if="hasOperation('authentication-source', 'delete')" command="delete" divided>删除</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div v-else-if="filteredSources.length" class="instance-grid">
        <InstanceCard
          v-for="row in filteredSources"
          :key="row.authenticationPluginInstanceId"
          :title="row.name"
          :subtitle="row.authenticationPluginInstanceId"
          :plugin-label="row.pluginDisplayName || row.authenticationPluginId"
          :icon-url="authenticationSourceIconUrl(row)"
          :enabled="row.enabled"
          :can-toggle="hasOperation('authentication-source', 'enable')"
          :can-delete="hasOperation('authentication-source', 'delete')"
          :warning="warningFor(row)"
          :facts="factsFor(row)"
          @enter="openDetail(row)"
          @toggle="(enabled) => toggle(row, enabled)"
          @delete="remove(row)"
        />
      </div>
      <div v-else class="admin-card">
        <div class="admin-card-body">
          <EmptyState
            v-if="sources.length === 0"
            title="还没有认证源"
            description="创建第一个认证源后，登录页会按排序展示可选认证方式。"
          >
            <el-button v-if="hasOperation('authentication-source', 'create')" type="primary" @click="openCreate">新建认证源</el-button>
          </EmptyState>
          <EmptyState
            v-else
            title="没有匹配的认证源"
            description="换个关键字或清空筛选条件后再试。"
          />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { hasOperation } from '../permissions.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { instanceViewMode, setInstanceViewMode } from '../utils/instanceViewMode.js'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import EmptyState from '../components/common/EmptyState.vue'
import InstanceCard from '../components/common/InstanceCard.vue'
import {
  authenticationSourceIconUrl,
  deleteSource,
  errorMessage,
  listPlugins,
  listSources,
  setSourceEnabled
} from '../api.js'

const router = useRouter()
const plugins = ref([])
const sources = ref([])
// 图片取流失败只隐藏该行图片，名称等列表数据不受影响。
const failedIcons = ref({})
const loading = ref(false)
const error = ref('')
const keyword = ref('')
const pluginFilter = ref('all')
const statusFilter = ref('all')
const viewModeOptions = [
  { label: '列表', value: 'list' },
  { label: '卡片', value: 'card' }
]

function iconFailed(row) {
  return !!failedIcons.value[row.authenticationPluginInstanceId]
}

function markIconFailed(row) {
  failedIcons.value = { ...failedIcons.value, [row.authenticationPluginInstanceId]: true }
}

function handleRowCommand(command, row) {
  if (command === 'delete') remove(row)
}

onMounted(loadAll)

const filteredSources = computed(() => {
  const needle = keyword.value.trim().toLowerCase()
  return sources.value.filter((row) => {
    if (pluginFilter.value !== 'all' && row.authenticationPluginId !== pluginFilter.value) return false
    if (statusFilter.value === 'enabled' && !row.enabled) return false
    if (statusFilter.value === 'disabled' && row.enabled) return false
    if (!needle) return true
    const haystack = [
      row.name,
      row.authenticationPluginInstanceId,
      row.authenticationPluginId,
      row.pluginDisplayName
    ].filter(Boolean).join(' ').toLowerCase()
    return haystack.includes(needle)
  })
})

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

function pluginOf(row) {
  return plugins.value.find((plugin) => plugin.authenticationPluginId === row.authenticationPluginId) || null
}

function warningFor(row) {
  if (!row.pluginAvailable) return '插件未加载'
  if (pluginOf(row)?.schemaStatus && pluginOf(row).schemaStatus !== 'OK') return '插件配置描述不可用'
  return ''
}

function factsFor(row) {
  return [
    { label: '映射字段', value: row.userFieldMapping || '—' },
    { label: '安全等级', value: row.authType ? `${row.authType} · 安全 ${row.securityLevel}` : `安全 ${row.securityLevel}` },
    { label: '展示排序', value: row.displayOrder ?? '—' }
  ]
}

function openCreate() {
  router.push({ name: 'authentication-source-new' })
}

function openDetail(row) {
  router.push({
    name: 'authentication-source-detail',
    params: { instanceId: row.authenticationPluginInstanceId }
  })
}

async function toggle(row, enabled) {
  try {
    await setSourceEnabled(row.authenticationPluginInstanceId, enabled)
    row.enabled = enabled
    ElMessage.success(enabled ? '认证源已启用' : '认证源已禁用')
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `删除认证源“${row.name}”？该操作不可恢复。`,
      '删除认证源',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteSource(row.authenticationPluginInstanceId)
    ElMessage.success('认证源已删除')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}
</script>

<style scoped>
.instance-name-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.instance-list-icon {
  width: 24px;
  height: 24px;
  border-radius: 6px;
  object-fit: contain;
  flex: none;
}
/* 名称列下的实例 ID 单行省略、不折行撑高行高，与应用实例列表同一口径。 */
.instance-id-text {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
