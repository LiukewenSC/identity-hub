<template>
  <div>
    <AdminPageHeader
      title="应用授权"
      description="配置每个应用的准入主体（用户、机构、角色）：只有命中的用户能进入应用；零准入行时无人可进入。"
    >
      <template #actions>
        <el-button :loading="loading" @click="loadAll">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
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

    <MasterDetailLayout>
      <template #left>
        <div class="admin-card">
          <div class="admin-card-head">
            <div>
              <h3 class="admin-card-title">应用</h3>
              <div class="admin-card-meta">共 {{ ordinaryApps.length }} 个普通应用</div>
            </div>
          </div>
          <div v-if="ordinaryApps.length" v-loading="loading" class="admin-select-list">
            <button
              v-for="row in ordinaryApps"
              :key="row.applicationPluginInstanceId"
              type="button"
              class="admin-select-row"
              :class="{ 'is-selected': row.applicationPluginInstanceId === selectedAppId }"
              @click="selectApp(row)"
            >
              <span class="admin-select-row-main">
                <span class="admin-primary-text">{{ row.name }}</span>
                <span class="admin-secondary-text">{{ row.applicationPluginInstanceKey }}</span>
              </span>
              <span class="admin-select-row-side">
                {{ row.systemId ? systemName(row.systemId) : '未绑定' }}
              </span>
            </button>
          </div>
          <div v-else class="admin-card-body">
            <EmptyState title="还没有普通应用" description="先在应用管理中创建应用实例，再回来配置准入。" />
          </div>
        </div>
      </template>

      <template #right>
        <div class="admin-card">
          <template v-if="selectedApp">
            <div class="admin-card-head">
              <div>
                <h3 class="admin-card-title">{{ selectedApp.name }}</h3>
                <div class="admin-card-meta">
                  <code class="org-detail-code">{{ selectedApp.applicationPluginInstanceKey }}</code>
                  <span>{{ selectedApp.pluginDisplayName || selectedApp.applicationPluginId }}</span>
                  <el-tag v-if="selectedApp.systemId" type="success" size="small" round>
                    {{ systemName(selectedApp.systemId) }}
                  </el-tag>
                  <el-tag v-else type="info" size="small" round>未绑定权限系统</el-tag>
                </div>
              </div>
              <el-button v-if="hasOperation('application-access', 'create')" type="primary" @click="openAddDialog">新增准入</el-button>
            </div>

            <div class="admin-card-body">
              <div class="admin-inline-form-row">
                <span class="admin-inline-form-label">权限系统绑定</span>
                <el-select v-model="bindingDraft" placeholder="未绑定（仅用户/机构准入）" clearable>
                  <el-option
                    v-for="system in bindableSystems"
                    :key="system.id"
                    :label="`${system.name} (${system.code})`"
                    :value="String(system.id)"
                  />
                </el-select>
                <el-button
                  v-if="hasOperation('application-instance', 'bind-system')"
                  :disabled="bindingDraft === (selectedApp.systemId ? String(selectedApp.systemId) : '')"
                  :loading="savingBinding"
                  @click="saveBinding"
                >
                  保存绑定
                </el-button>
              </div>
              <p class="admin-hint" style="margin: 0 0 12px">
                未绑定权限系统时只能配置用户、机构准入；绑定后可选择该系统下的角色。
              </p>

              <el-alert
                v-if="!grantsLoading && grants.length === 0"
                class="admin-page-alert"
                title="当前没有任何准入行：所有用户都无法进入该应用（失败关闭），请先新增准入。"
                type="warning"
                :closable="false"
                show-icon
              />

              <el-table v-loading="grantsLoading" :data="grants" row-key="id">
                <el-table-column label="主体类型" width="130">
                  <template #default="{ row }">
                    <el-tag size="small" effect="plain">{{ subjectTypeLabel(row.subject) }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="主体表达式" min-width="260">
                  <template #default="{ row }">
                    <code class="org-detail-code">{{ row.subject }}</code>
                  </template>
                </el-table-column>
                <el-table-column label="展示名" min-width="160">
                  <template #default="{ row }">
                    <span v-if="row.displayName">{{ row.displayName }}</span>
                    <span v-else class="admin-secondary-text">—</span>
                  </template>
                </el-table-column>
                <el-table-column label="操作" width="90" align="right">
                  <template #default="{ row }">
                    <el-button v-if="hasOperation('application-access', 'delete')" link type="danger" size="small" @click="removeGrant(row)">删除</el-button>
                  </template>
                </el-table-column>
                <template #empty>
                  <EmptyState title="暂无准入行" description="新增用户、机构或角色准入后，对应主体可进入该应用。" />
                </template>
              </el-table>
            </div>
          </template>
          <div v-else class="admin-card-body">
            <EmptyState title="选择一个应用" description="从左侧选择应用以维护其准入主体。" />
          </div>
        </div>
      </template>
    </MasterDetailLayout>

    <el-dialog v-model="dialogVisible" title="新增准入" width="620px">
      <el-alert
        v-if="dialogError"
        class="admin-page-alert"
        :title="dialogError"
        type="error"
        :closable="false"
        show-icon
      />
      <el-form label-width="110px">
        <SubjectSelector
          v-model="draft"
          :roles="roles"
          :users="users"
          :departments="departments"
          :system-code="boundSystemCode"
          :role-disabled="!selectedApp?.systemId"
        />
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!draftPreview" :loading="saving" @click="saveGrant">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { hasOperation } from '../permissions.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import MasterDetailLayout from '../components/layout/MasterDetailLayout.vue'
import EmptyState from '../components/common/EmptyState.vue'
import SubjectSelector from '../components/SubjectSelector.vue'
import { buildSubjectExpression, subjectTypeLabelOf } from '../components/subjectExpression.js'
import {
  addApplicationAccessGrant,
  deleteApplicationAccessGrant,
  errorMessage,
  listApplicationAccessGrants,
  listApplicationOptions,
  listDepartmentOptions,
  listPermissionSystems,
  listRoles,
  listUserOptions,
  setApplicationPermissionSystem
} from '../api.js'

const SYSTEM_APP_IDS = new Set(['identity-hub-admin', 'identity-hub-portal'])

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const grantsLoading = ref(false)
const saving = ref(false)
const savingBinding = ref(false)
const error = ref('')
const apps = ref([])
const systems = ref([])
const users = ref([])
const departments = ref([])
const roles = ref([])
const grants = ref([])
const selectedAppId = ref('')
const bindingDraft = ref('')
const dialogVisible = ref(false)
const dialogError = ref('')
const draft = ref({ subjectType: 'USER', userId: '', deptId: '', roleId: '' })

const ordinaryApps = computed(() =>
  apps.value.filter((app) => !SYSTEM_APP_IDS.has(app.applicationPluginInstanceId)))
const selectedApp = computed(() =>
  ordinaryApps.value.find((app) => app.applicationPluginInstanceId === selectedAppId.value) || null)
const bindableSystems = computed(() => systems.value.filter((system) => !system.builtin && system.enabled))
const boundSystemCode = computed(() => {
  if (!selectedApp.value?.systemId) return ''
  return systems.value.find((system) => String(system.id) === String(selectedApp.value.systemId))?.code || ''
})
const draftPreview = computed(() => buildSubjectExpression(draft.value, {
  roles: roles.value,
  users: users.value,
  departments: departments.value,
  systemCode: boundSystemCode.value
}))

function systemName(systemId) {
  return systems.value.find((system) => String(system.id) === String(systemId))?.name || String(systemId)
}

function subjectTypeLabel(subject) {
  return subjectTypeLabelOf(subject)
}

// 选中态以主键写入 URL（appId），与组织与人员 deptId 的约定一致，刷新可还原。
async function syncAppIdToUrl(id) {
  if (id && String(route.query.appId || '') !== String(id)) {
    await router.replace({ path: route.path, query: { ...route.query, appId: String(id) } })
  }
}

watch(() => route.query.appId, (value) => {
  const id = value ? String(value) : ''
  if (!id || id === selectedAppId.value || !apps.value.length) return
  const app = ordinaryApps.value.find((item) => item.applicationPluginInstanceId === id)
  if (app) selectApp(app, { skipUrlSync: true })
})

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const [appResponse, systemResponse, userResponse, deptResponse] = await Promise.all([
      listApplicationOptions(),
      listPermissionSystems(),
      listUserOptions({ limit: 200 }),
      listDepartmentOptions()
    ])
    apps.value = appResponse.data?.data || []
    systems.value = systemResponse.data?.data || []
    users.value = userResponse.data?.data || []
    departments.value = deptResponse.data?.data || []
    const requestedId = route.query.appId ? String(route.query.appId) : ''
    const initial = ordinaryApps.value.find((app) => app.applicationPluginInstanceId === requestedId)
      || ordinaryApps.value[0]
      || null
    selectedAppId.value = initial?.applicationPluginInstanceId || ''
    if (initial) await syncAppIdToUrl(initial.applicationPluginInstanceId)
    await selectApp(initial, { reloadRoles: true, skipUrlSync: true })
  } catch (err) {
    error.value = errorMessage(err)
  } finally {
    loading.value = false
  }
}

async function selectApp(app, options = {}) {
  const target = app?.applicationPluginInstanceId ? app : selectedApp.value
  if (!target) {
    grants.value = []
    roles.value = []
    return
  }
  selectedAppId.value = target.applicationPluginInstanceId
  bindingDraft.value = target.systemId ? String(target.systemId) : ''
  if (!options.skipUrlSync) await syncAppIdToUrl(target.applicationPluginInstanceId)
  grantsLoading.value = true
  try {
    const [grantResponse, roleResponse] = await Promise.all([
      listApplicationAccessGrants(target.applicationPluginInstanceId),
      target.systemId
        ? listRoles(target.systemId).catch(() => ({ data: { data: [] } }))
        : Promise.resolve({ data: { data: [] } })
    ])
    grants.value = grantResponse.data?.data || []
    roles.value = roleResponse.data?.data || []
  } catch (err) {
    error.value = errorMessage(err)
    grants.value = []
  } finally {
    grantsLoading.value = false
  }
}

async function saveBinding() {
  if (!selectedApp.value) return
  savingBinding.value = true
  try {
    const systemId = bindingDraft.value ? bindingDraft.value : null
    const response = await setApplicationPermissionSystem(selectedApp.value.applicationPluginInstanceId, systemId)
    const updated = response.data?.data
    if (updated) {
      const index = apps.value.findIndex(
        (app) => app.applicationPluginInstanceId === updated.applicationPluginInstanceId)
      if (index >= 0) apps.value[index] = { ...apps.value[index], ...updated }
    }
    ElMessage.success('绑定已保存')
    await selectApp(selectedApp.value, { skipUrlSync: true })
  } catch (err) {
    ElMessage.error(errorMessage(err))
  } finally {
    savingBinding.value = false
  }
}

function openAddDialog() {
  dialogError.value = ''
  draft.value = {
    subjectType: selectedApp.value?.systemId ? 'ROLE' : 'USER',
    userId: '',
    deptId: '',
    roleId: ''
  }
  dialogVisible.value = true
}

async function saveGrant() {
  if (!selectedApp.value || !draftPreview.value) return
  saving.value = true
  dialogError.value = ''
  try {
    await addApplicationAccessGrant(selectedApp.value.applicationPluginInstanceId, {
      subjectType: draft.value.subjectType,
      userId: draft.value.userId || null,
      deptId: draft.value.deptId || null,
      roleId: draft.value.roleId || null
    })
    ElMessage.success('准入行已保存')
    dialogVisible.value = false
    await selectApp(selectedApp.value, { skipUrlSync: true })
  } catch (err) {
    dialogError.value = errorMessage(err)
  } finally {
    saving.value = false
  }
}

async function removeGrant(row) {
  if (!selectedApp.value) return
  try {
    await ElMessageBox.confirm(
      `确认删除准入行 ${row.subject}？删除后对应主体将无法进入该应用。`,
      '删除准入行',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  } catch {
    return
  }
  try {
    await deleteApplicationAccessGrant(selectedApp.value.applicationPluginInstanceId, row.id)
    ElMessage.success('准入行已删除')
    await selectApp(selectedApp.value, { skipUrlSync: true })
  } catch (err) {
    ElMessage.error(errorMessage(err))
  }
}

loadAll()
</script>
