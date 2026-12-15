<template>
  <div>
    <AdminPageHeader
      title="系统应用授权"
      description="内置系统应用的固定准入规则：管理端按准入角色集合放行，用户端登录完成即可进入。"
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
          :data="systemApps"
          row-key="applicationPluginInstanceId"
          highlight-current-row
          @row-click="selectApp"
        >
          <el-table-column label="系统应用" min-width="200">
            <template #default="{ row }">
              <div class="admin-primary-cell">
                <span>{{ row.name }}</span>
                <span class="admin-secondary-text">{{ row.applicationPluginInstanceKey }}</span>
                <div class="admin-inline-tags">
                  <el-tag type="primary" size="small" round>系统内置</el-tag>
                </div>
              </div>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState title="系统应用未就绪" description="未找到管理端或用户端系统应用实例。" />
          </template>
        </el-table>
      </div>

      <div class="admin-card app-auth-detail">
        <template v-if="selectedApp">
          <div class="app-auth-detail-head">
            <div>
              <h3>{{ selectedApp.name }}</h3>
              <p class="admin-secondary-text">{{ selectedApp.applicationPluginInstanceKey }} · 系统内置</p>
            </div>
            <el-button v-if="isAdminApp && hasOperation('system-application-access', 'create')" type="primary" @click="openAddDialog">新增准入角色</el-button>
          </div>

          <template v-if="isAdminApp">
            <el-alert
              class="admin-page-alert"
              title="准入规则：持有以下任一内置系统角色的用户可进入管理端（至少保留一行；系统管理员 platform-admin 不可删除、不可停用、不可清空全部持有者）。"
              type="info"
              :closable="false"
              show-icon
            />
            <el-table v-loading="grantsLoading" :data="grants" row-key="id">
              <el-table-column label="准入角色" min-width="180">
                <template #default="{ row }">
                  <span v-if="row.displayName">{{ row.displayName }}</span>
                  <span v-else class="admin-secondary-text">—</span>
                </template>
              </el-table-column>
              <el-table-column label="主体表达式" min-width="280">
                <template #default="{ row }">
                  <code class="org-detail-code">{{ row.subject }}</code>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="90" align="right">
                <template #default="{ row }">
                  <el-button v-if="hasOperation('system-application-access', 'delete')" link type="danger" size="small" @click="removeGrant(row)">删除</el-button>
                </template>
              </el-table-column>
              <template #empty>
                <EmptyState title="暂无准入角色" description="无人可进入管理端，请立即新增准入角色行。" />
              </template>
            </el-table>
          </template>

          <template v-else>
            <el-descriptions :column="1" border>
              <el-descriptions-item label="准入规则">
                任意已完成登录的用户可进入用户端（固定规则，不可配置）
              </el-descriptions-item>
              <el-descriptions-item label="说明">
                用户登录后在门户只看到自己被普通应用准入行授权的应用；本应用不设准入行。
              </el-descriptions-item>
            </el-descriptions>
          </template>
        </template>
        <EmptyState v-else title="选择一个系统应用" description="从左侧选择管理端或用户端查看其准入规则。" />
      </div>
    </div>

    <el-dialog v-model="dialogVisible" title="新增准入角色" width="620px">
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
          :roles="builtinRoles"
          :users="[]"
          :departments="[]"
          :system-code="builtinCode"
          only-role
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
import { buildSubjectExpression } from '../components/subjectExpression.js'
import {
  addApplicationAccessGrant,
  deleteApplicationAccessGrant,
  errorMessage,
  listApplicationAccessGrants,
  listPermissionSystems,
  listRoles,
  listSystemApplicationInstances
} from '../api.js'

const ADMIN_APP_ID = 'identity-hub-admin'
const PORTAL_APP_ID = 'identity-hub-portal'

const loading = ref(false)
const grantsLoading = ref(false)
const saving = ref(false)
const error = ref('')
const apps = ref([])
const systems = ref([])
const builtinRoles = ref([])
const grants = ref([])
const selectedAppId = ref(ADMIN_APP_ID)
const dialogVisible = ref(false)
const dialogError = ref('')
const draft = ref({ subjectType: 'ROLE', userId: '', deptId: '', roleId: '' })

const systemApps = computed(() => {
  const wanted = [ADMIN_APP_ID, PORTAL_APP_ID]
  return wanted
    .map((id) => apps.value.find((app) => app.applicationPluginInstanceId === id))
    .filter(Boolean)
})
const selectedApp = computed(() =>
  systemApps.value.find((app) => app.applicationPluginInstanceId === selectedAppId.value) || null)
const isAdminApp = computed(() => selectedApp.value?.applicationPluginInstanceId === ADMIN_APP_ID)
const builtinSystem = computed(() => systems.value.find((system) => system.builtin) || null)
const builtinCode = computed(() => builtinSystem.value?.code || '')
const draftPreview = computed(() => buildSubjectExpression(draft.value, {
  roles: builtinRoles.value,
  users: [],
  departments: [],
  systemCode: builtinCode.value
}))

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const [appResponse, systemResponse] = await Promise.all([
      listSystemApplicationInstances(),
      listPermissionSystems()
    ])
    apps.value = appResponse.data?.data || []
    systems.value = systemResponse.data?.data || []
    if (builtinSystem.value) {
      const roleResponse = await listRoles(builtinSystem.value.id)
      builtinRoles.value = roleResponse.data?.data || []
    } else {
      builtinRoles.value = []
    }
    await selectApp(selectedApp.value || systemApps.value[0])
  } catch (err) {
    error.value = errorMessage(err)
  } finally {
    loading.value = false
  }
}

async function selectApp(app) {
  const target = app?.applicationPluginInstanceId ? app : selectedApp.value
  if (!target) {
    grants.value = []
    return
  }
  selectedAppId.value = target.applicationPluginInstanceId
  if (target.applicationPluginInstanceId !== ADMIN_APP_ID) {
    grants.value = []
    return
  }
  grantsLoading.value = true
  try {
    const response = await listApplicationAccessGrants(ADMIN_APP_ID)
    grants.value = response.data?.data || []
  } catch (err) {
    error.value = errorMessage(err)
    grants.value = []
  } finally {
    grantsLoading.value = false
  }
}

function openAddDialog() {
  dialogError.value = ''
  draft.value = { subjectType: 'ROLE', userId: '', deptId: '', roleId: '' }
  dialogVisible.value = true
}

async function saveGrant() {
  if (!draftPreview.value) return
  saving.value = true
  dialogError.value = ''
  try {
    await addApplicationAccessGrant(ADMIN_APP_ID, {
      subjectType: 'ROLE',
      userId: null,
      deptId: null,
      roleId: draft.value.roleId || null
    })
    ElMessage.success('准入角色已保存')
    dialogVisible.value = false
    await selectApp(selectedApp.value)
  } catch (err) {
    dialogError.value = errorMessage(err)
  } finally {
    saving.value = false
  }
}

async function removeGrant(row) {
  try {
    await ElMessageBox.confirm(
      `确认删除准入角色 ${row.subject}？删除后持有该角色的用户将无法进入管理端。`,
      '删除准入角色',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  } catch {
    return
  }
  try {
    await deleteApplicationAccessGrant(ADMIN_APP_ID, row.id)
    ElMessage.success('准入角色已删除')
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
  grid-template-columns: minmax(280px, 360px) 1fr;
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
@media (max-width: 960px) {
  .app-auth-layout {
    grid-template-columns: 1fr;
  }
}
</style>
