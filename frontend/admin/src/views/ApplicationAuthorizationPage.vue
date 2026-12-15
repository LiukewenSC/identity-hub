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

    <div class="app-auth-layout">
      <div class="admin-card admin-table-card app-auth-apps">
        <el-table
          v-loading="loading"
          :data="ordinaryApps"
          row-key="applicationPluginInstanceId"
          highlight-current-row
          @row-click="selectApp"
        >
          <el-table-column label="应用" min-width="180">
            <template #default="{ row }">
              <div class="admin-primary-cell">
                <span>{{ row.name }}</span>
                <span class="admin-secondary-text">{{ row.applicationPluginInstanceId }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="绑定权限系统" width="140">
            <template #default="{ row }">
              <span v-if="row.systemId">{{ systemName(row.systemId) }}</span>
              <span v-else class="admin-secondary-text">未绑定</span>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState title="还没有普通应用" description="先在应用管理中创建应用实例，再回来配置准入。" />
          </template>
        </el-table>
      </div>

      <div class="admin-card app-auth-detail">
        <template v-if="selectedApp">
          <div class="app-auth-detail-head">
            <div>
              <h3>{{ selectedApp.name }}</h3>
              <p class="admin-secondary-text">
                {{ selectedApp.applicationPluginInstanceId }}
              </p>
            </div>
            <el-button v-if="hasOperation('application-access', 'create')" type="primary" @click="openAddDialog">新增准入</el-button>
          </div>

          <el-form label-width="110px" class="app-auth-binding">
            <el-form-item label="权限系统绑定">
              <el-select v-model="bindingDraft" placeholder="未绑定（仅用户/机构准入）" clearable>
                <el-option
                  v-for="system in bindableSystems"
                  :key="system.id"
                  :label="`${system.name} (${system.code})`"
                  :value="String(system.id)"
                />
              </el-select>
              <el-button
                v-if="hasOperation('application-instance', 'bind-system')" class="app-auth-binding-save"
                :disabled="bindingDraft === (selectedApp.systemId ? String(selectedApp.systemId) : '')"
                :loading="savingBinding"
                @click="saveBinding"
              >
                保存绑定
              </el-button>
            </el-form-item>
          </el-form>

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
        </template>
        <EmptyState v-else title="选择一个应用" description="从左侧选择应用以维护其准入主体。" />
      </div>
    </div>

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
import { hasOperation } from '../permissions.js'
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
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
    if (!ordinaryApps.value.some((app) => app.applicationPluginInstanceId === selectedAppId.value)) {
      selectedAppId.value = ordinaryApps.value[0]?.applicationPluginInstanceId || ''
    }
    await selectApp(selectedApp.value, { reloadRoles: true })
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
    await selectApp(selectedApp.value)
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
    await selectApp(selectedApp.value)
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
    await selectApp(selectedApp.value)
  } catch (err) {
    ElMessage.error(errorMessage(err))
  }
}

loadAll()
</script>

<style scoped>
.app-auth-layout {
  display: grid;
  grid-template-columns: minmax(300px, 380px) 1fr;
  gap: 16px;
  align-items: start;
}
.app-auth-detail-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 8px;
}
.app-auth-detail-head h3 {
  margin: 0 0 4px;
}
.app-auth-detail-head p {
  margin: 0;
}
.app-auth-binding {
  margin-bottom: 4px;
}
.app-auth-binding-save {
  margin-left: 8px;
}
@media (max-width: 960px) {
  .app-auth-layout {
    grid-template-columns: 1fr;
  }
}
</style>
