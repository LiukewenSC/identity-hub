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

    <MasterDetailLayout>
      <template #left>
        <div class="admin-card">
          <div class="admin-card-head">
            <div>
              <h3 class="admin-card-title">系统应用</h3>
              <div class="admin-card-meta">内置应用不设准入行以外的绑定关系</div>
            </div>
          </div>
          <div v-if="systemApps.length" v-loading="loading" class="admin-select-list">
            <button
              v-for="row in systemApps"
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
              <el-tag type="primary" size="small" round>系统内置</el-tag>
            </button>
          </div>
          <div v-else class="admin-card-body">
            <EmptyState title="系统应用未就绪" description="未找到管理端或用户端系统应用实例。" />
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
                  <span>系统内置</span>
                </div>
              </div>
              <el-button v-if="isAdminApp && hasOperation('system-application-access', 'create')" type="primary" @click="openAddDialog">新增准入角色</el-button>
            </div>

            <div class="admin-card-body">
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
            </div>
          </template>
          <div v-else class="admin-card-body">
            <EmptyState title="选择一个系统应用" description="从左侧选择管理端或用户端查看其准入规则。" />
          </div>
        </div>
      </template>
    </MasterDetailLayout>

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
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { hasOperation } from '../permissions.js'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import MasterDetailLayout from '../components/layout/MasterDetailLayout.vue'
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

const route = useRoute()
const router = useRouter()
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

// 选中态以主键写入 URL（appId），与组织与人员 deptId 的约定一致，刷新可还原；无效时回退管理端应用。
async function syncAppIdToUrl(id) {
  if (id && String(route.query.appId || '') !== String(id)) {
    await router.replace({ path: route.path, query: { ...route.query, appId: String(id) } })
  }
}

watch(() => route.query.appId, (value) => {
  const id = value ? String(value) : ''
  if (!id || id === selectedAppId.value || !apps.value.length) return
  const app = systemApps.value.find((item) => item.applicationPluginInstanceId === id)
  if (app) selectApp(app, { skipUrlSync: true })
})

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
    const requestedId = route.query.appId ? String(route.query.appId) : ''
    const initial = systemApps.value.find((app) => app.applicationPluginInstanceId === requestedId)
      || systemApps.value.find((app) => app.applicationPluginInstanceId === ADMIN_APP_ID)
      || systemApps.value[0]
      || null
    selectedAppId.value = initial?.applicationPluginInstanceId || ADMIN_APP_ID
    if (initial) await syncAppIdToUrl(initial.applicationPluginInstanceId)
    await selectApp(initial, { skipUrlSync: true })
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
    return
  }
  selectedAppId.value = target.applicationPluginInstanceId
  if (!options.skipUrlSync) await syncAppIdToUrl(target.applicationPluginInstanceId)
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
    await addApplicationAccessGrant(ADMIN_APP_ID, { subjectType: 'ROLE', userId: null, deptId: null, roleId: draft.value.roleId || null })
    ElMessage.success('准入角色已保存')
    dialogVisible.value = false
    await selectApp(selectedApp.value, { skipUrlSync: true })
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
    await selectApp(selectedApp.value, { skipUrlSync: true })
  } catch (err) {
    ElMessage.error(errorMessage(err))
  }
}

loadAll()
</script>
