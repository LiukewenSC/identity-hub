<template>
  <div>
    <AdminPageHeader
      title="应用实例"
      description="管理 OAuth2、OIDC 和 SAML 应用接入实例。"
    >
      <template #actions>
        <el-button :loading="loading" @click="loadAll">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
        <el-button v-if="hasOperation('application-instance', 'create')" type="primary" @click="openCreate">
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

    <div class="instance-list-toolbar">
      <el-input
        v-model="keyword"
        clearable
        placeholder="搜索名称 / 实例 ID / 应用标识"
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
          :key="plugin.applicationPluginId"
          :label="plugin.displayName || plugin.applicationPluginId"
          :value="plugin.applicationPluginId"
        />
      </el-select>
      <el-select v-model="statusFilter" placeholder="全部状态" style="width: 140px">
        <el-option label="全部状态" value="all" />
        <el-option label="启用" value="enabled" />
        <el-option label="禁用" value="disabled" />
      </el-select>
      <span class="admin-secondary-text">共 {{ filteredInstances.length }} 个</span>
      <span style="flex: 1" />
      <el-segmented
        :model-value="instanceViewMode"
        :options="viewModeOptions"
        @change="setInstanceViewMode"
      />
    </div>

    <div v-loading="loading">
      <div v-if="instanceViewMode === 'list' && filteredInstances.length" class="admin-card admin-table-card">
        <el-table :data="filteredInstances" row-key="applicationPluginInstanceId">
          <el-table-column label="名称" min-width="140">
            <template #default="{ row }">
              <div class="admin-primary-cell">
                <span class="instance-name-cell">
                  <img
                    v-if="!iconFailed(row)"
                    :src="applicationIconUrl(row)"
                    :alt="row.name"
                    class="instance-list-icon"
                    @error="markIconFailed(row)"
                  />
                  <span class="admin-primary-text">{{ row.name }}</span>
                </span>
                <span class="admin-secondary-text instance-id-text">{{ row.applicationPluginInstanceId }}</span>
                <div v-if="row.requireSecondAuth" class="admin-inline-tags">
                  <el-tag type="warning" size="small" round>要求第二步</el-tag>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="插件" min-width="140">
            <template #default="{ row }">
              <div>{{ row.pluginDisplayName || row.applicationPluginId }}</div>
              <div class="admin-secondary-text">
                {{ row.applicationPluginId }}
                <span v-if="warningFor(row)" class="admin-warning-inline">{{ warningFor(row) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="应用标识" width="200">
            <template #default="{ row }">
              <code class="org-detail-code application-key-code">{{ row.applicationPluginInstanceKey }}</code>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="105">
            <template #default="{ row }">
              <el-switch :model-value="row.enabled" :disabled="!hasOperation('application-instance', 'enable')" @change="(enabled) => toggle(row, enabled)" />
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
                      <el-dropdown-item v-if="hasOperation('application-instance', 'delete')" command="delete" divided>删除</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div v-else-if="filteredInstances.length" class="instance-grid">
        <InstanceCard
          v-for="row in filteredInstances"
          :key="row.applicationPluginInstanceId"
          :title="row.name"
          :subtitle="row.applicationPluginInstanceId"
          :plugin-label="row.pluginDisplayName || row.applicationPluginId"
          :icon-url="applicationIconUrl(row)"
          :enabled="row.enabled"
          :can-toggle="hasOperation('application-instance', 'enable')"
          :can-delete="hasOperation('application-instance', 'delete')"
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
            v-if="instances.length === 0"
            title="还没有可管理的应用实例"
            description="创建第一个普通应用实例后，SP 才能通过对应协议发起登录。"
          >
            <el-button v-if="hasOperation('application-instance', 'create')" type="primary" @click="openCreate">新建应用</el-button>
          </EmptyState>
          <EmptyState
            v-else
            title="没有匹配的应用实例"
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
  applicationIconUrl,
  deleteApplicationPluginInstance,
  errorMessage,
  listApplicationPluginInstances,
  listApplicationPlugins,
  setApplicationPluginInstanceEnabled
} from '../api.js'

const router = useRouter()
const plugins = ref([])
const instances = ref([])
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

function handleRowCommand(command, row) {
  if (command === 'delete') remove(row)
}

function iconFailed(row) {
  return !!failedIcons.value[row.applicationPluginInstanceId]
}

function markIconFailed(row) {
  failedIcons.value = { ...failedIcons.value, [row.applicationPluginInstanceId]: true }
}

onMounted(loadAll)

const filteredInstances = computed(() => {
  const needle = keyword.value.trim().toLowerCase()
  return instances.value.filter((row) => {
    if (pluginFilter.value !== 'all' && row.applicationPluginId !== pluginFilter.value) return false
    if (statusFilter.value === 'enabled' && !row.enabled) return false
    if (statusFilter.value === 'disabled' && row.enabled) return false
    if (!needle) return true
    const haystack = [
      row.name,
      row.applicationPluginInstanceId,
      row.applicationPluginInstanceKey,
      row.pluginDisplayName,
      row.applicationPluginId
    ].filter(Boolean).join(' ').toLowerCase()
    return haystack.includes(needle)
  })
})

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

function pluginOf(row) {
  return plugins.value.find((plugin) => plugin.applicationPluginId === row.applicationPluginId) || null
}

function warningFor(row) {
  if (!row.pluginAvailable) return '插件未加载'
  if (pluginOf(row)?.schemaStatus && pluginOf(row).schemaStatus !== 'OK') return '插件配置描述不可用'
  return ''
}

function factsFor(row) {
  return [
    { label: '应用标识', value: row.applicationPluginInstanceKey || '—' },
    { label: '插件 ID', value: row.applicationPluginId || '—' },
    { label: '要求第二步', value: row.requireSecondAuth ? '是' : '否' }
  ]
}

function openCreate() {
  router.push({ name: 'application-instance-new' })
}

function openDetail(row) {
  router.push({
    name: 'application-instance-detail',
    params: { instanceId: row.applicationPluginInstanceId }
  })
}

async function toggle(row, enabled) {
  try {
    await setApplicationPluginInstanceEnabled(row.applicationPluginInstanceId, enabled)
    row.enabled = enabled
    ElMessage.success(enabled ? '应用已启用' : '应用已禁用')
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function remove(row) {
  try {
    await ElMessageBox.confirm(
      `删除应用“${row.name}”？该操作不可恢复。`,
      '删除应用',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteApplicationPluginInstance(row.applicationPluginInstanceId)
    ElMessage.success('应用实例已删除')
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
/* 应用标识多为连字符长键，禁止折行以免撑高行高，与认证源列表行高保持一致。 */
.application-key-code {
  white-space: nowrap;
}
/* 名称列下的实例 ID 与认证源列表同一口径：单行省略，不折行撑高行高。 */
.instance-id-text {
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
