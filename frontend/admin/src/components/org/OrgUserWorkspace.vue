<template>
  <div class="org-workspace">
    <AdminPageHeader
      title="组织与人员"
      description="左侧选择部门，右侧管理当前部门的人员；新建用户会自动挂到当前部门。"
    >
      <template #actions>
        <el-button :loading="treeLoading || userLoading" @click="refresh">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
        <el-button v-if="hasOperation('user', 'create')" type="primary" @click="openCreateUser">
          <el-icon><Plus /></el-icon>
          <span>新建用户</span>
        </el-button>
      </template>
    </AdminPageHeader>

    <MasterDetailLayout class="admin-master-detail--tall">
      <template #left>
      <section class="admin-card org-panel">
        <OrgTreePanel
          :tree="tree"
          :selected-id="selectedDeptId"
          :loading="treeLoading"
          :error="treeError"
          :include-archived="includeArchived"
          :total-people="totalPeople"
          @select="selectDepartment"
          @create-root="openCreateRoot"
          @create-child="openCreateChild"
          @edit="openEditDepartment"
          @move="openMoveDepartment"
          @archive="handleArchiveDepartment"
          @toggle-archived="toggleArchived"
          @refresh="refresh"
        />
      </section>
      </template>

      <template #right>
      <section class="admin-card org-content">
        <div class="org-content-header">
          <div class="org-breadcrumb">
            <span
              class="org-breadcrumb-current"
              role="button"
              tabindex="0"
              @click="selectDepartment(null)"
              @keydown.enter.prevent="selectDepartment(null)"
            >
              全部人员
            </span>
            <template v-for="(node, index) in breadcrumb" :key="node.id">
              <span class="org-breadcrumb-sep">/</span>
              <span :class="{ 'org-breadcrumb-current': index === breadcrumb.length - 1 }">
                {{ node.name }}
              </span>
            </template>
          </div>

          <div v-if="selectedDept" class="org-detail-row">
            <div>
              <h2 class="org-detail-title">{{ selectedDept.name }}</h2>
              <div class="org-detail-meta">
                <span class="org-detail-code">{{ selectedDept.deptCode }}</span>
                <span>直属 {{ selectedDept.primaryUserCount ?? 0 }} 人</span>
                <span>含下级 {{ selectedDept.subtreePrimaryUserCount ?? 0 }} 人</span>
                <el-tag v-if="selectedDept.archived" type="info" size="small" round>归档</el-tag>
              </div>
            </div>
            <div class="org-detail-actions">
              <el-button
                v-if="!selectedDept.archived && hasOperation('department', 'create')"
                size="small"
                @click="openCreateChild(selectedDept)"
              >
                新建子部门
              </el-button>
              <el-button
                v-if="!selectedDept.archived && hasOperation('department', 'update')"
                size="small"
                @click="openEditDepartment(selectedDept)"
              >
                编辑
              </el-button>
              <el-button
                v-if="!isRootSelected && !selectedDept.archived && hasOperation('department', 'update')"
                size="small"
                @click="openMoveDepartment(selectedDept)"
              >
                移动
              </el-button>
              <el-button
                v-if="!isRootSelected && !selectedDept.archived && hasOperation('department', 'archive')"
                size="small"
                type="danger"
                plain
                @click="handleArchiveDepartment(selectedDept)"
              >
                归档
              </el-button>
            </div>
          </div>

          <div v-else class="org-detail-row">
            <div>
              <h2 class="org-detail-title">全部人员</h2>
              <div class="org-detail-meta">
                <span>组织内共 {{ totalPeople }} 人</span>
              </div>
            </div>
          </div>
        </div>

        <UserFilters
          :keyword="keyword"
          :status="status"
          :include-descendants="includeDescendants"
          :primary-only="primaryOnly"
          :selected-dept-id="selectedDeptId"
          :loading="userLoading"
          @change="handleFilterChange"
        />

        <div class="org-content-table">
          <div v-if="userError" class="admin-error">{{ userError }}</div>
          <UserTable
            :users="users"
            :loading="userLoading"
            :total="total"
            :page="page"
            :size="size"
            :selected-dept-id="selectedDeptId"
            :primary-dept-ids="primaryDeptIds"
            :primary-only="primaryOnly"
            :empty-title="emptyTitle"
            :empty-description="emptyDescription"
            @edit="openEditUser"
            @row-click="openEditUser"
            @create-user="openCreateUser"
            @toggle-enabled="handleToggleEnabled"
            @toggle-locked="handleToggleLocked"
            @toggle-archived="handleToggleArchived"
            @reset-password="openResetPassword"
            @unlock-auto-lock="handleUnlockAutoLock"
            @toggle-credential="handleToggleCredential"
            @page-change="handlePageChange"
            @size-change="handleSizeChange"
          />
        </div>
      </section>
      </template>
    </MasterDetailLayout>

    <DepartmentDrawer
      :model-value="departmentDrawerVisible"
      :mode="departmentMode"
      :department="editingDepartment"
      :parent-id="departmentParentId"
      :department-tree="tree"
      :saving="departmentSaving"
      :error="departmentError"
      @update:model-value="departmentDrawerVisible = $event"
      @submit="handleDepartmentSubmit"
      @cancel="resetDepartmentDrawer"
    />

    <MoveDepartmentDialog
      :model-value="moveDialogVisible"
      :department="movingDepartment"
      :department-tree="tree"
      :saving="moveSaving"
      :error="moveError"
      @update:model-value="moveDialogVisible = $event"
      @submit="handleMoveSubmit"
      @cancel="resetMoveDialog"
    />

    <UserDrawer
      :model-value="userDrawerVisible"
      :mode="userMode"
      :user="editingUser"
      :department-tree="tree"
      :preset-dept-id="presetDeptId"
      :saving="userSaving"
      :error="userFormError"
      @update:model-value="userDrawerVisible = $event"
      @submit="handleUserSubmit"
      @cancel="resetUserDrawer"
      @avatar-changed="loadUsers"
    />

    <ResetPasswordDialog
      :model-value="passwordDialogVisible"
      :user="passwordUser"
      :saving="passwordSaving"
      :error="passwordError"
      @update:model-value="passwordDialogVisible = $event"
      @submit="handleResetPassword"
      @cancel="resetPasswordDialog"
    />
  </div>
</template>

<script setup>
import { hasOperation } from '../../permissions.js'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../layout/AdminPageHeader.vue'
import MasterDetailLayout from '../layout/MasterDetailLayout.vue'
import OrgTreePanel from './OrgTreePanel.vue'
import DepartmentDrawer from './DepartmentDrawer.vue'
import MoveDepartmentDialog from './MoveDepartmentDialog.vue'
import UserFilters from '../user/UserFilters.vue'
import UserTable from '../user/UserTable.vue'
import UserDrawer from '../user/UserDrawer.vue'
import ResetPasswordDialog from '../user/ResetPasswordDialog.vue'
import {
  archiveDepartment,
  createDepartment,
  createUser,
  errorMessage,
  getDepartment,
  getUser,
  listDepartmentTree,
  listUsers,
  resetUserPassword,
  setUserArchived,
  setUserCredentialEnabled,
  unlockUserAutoLock,
  setUserEnabled,
  setUserLocked,
  updateDepartment,
  updateUser
} from '../../api.js'
import {
  collectDepartmentIds,
  findDepartmentNode,
  findDepartmentPath
} from '../../utils/departmentTree.js'

const ARCHIVED_KEY = 'identity_hub_admin_include_archived'

const route = useRoute()
const router = useRouter()

const tree = ref([])
const treeLoading = ref(false)
const treeError = ref('')
const treeLoaded = ref(false)
const includeArchived = ref(localStorage.getItem(ARCHIVED_KEY) === '1')

const users = ref([])
const total = ref(0)
const userLoading = ref(false)
const userError = ref('')
let userAbortController = null

const departmentDrawerVisible = ref(false)
const departmentMode = ref('create')
const editingDepartment = ref(null)
const departmentParentId = ref('0')
const departmentSaving = ref(false)
const departmentError = ref('')

const moveDialogVisible = ref(false)
const movingDepartment = ref(null)
const moveSaving = ref(false)
const moveError = ref('')

const userDrawerVisible = ref(false)
const userMode = ref('create')
const editingUser = ref(null)
const presetDeptId = ref('')
const userSaving = ref(false)
const userFormError = ref('')

const passwordDialogVisible = ref(false)
const passwordUser = ref(null)
const passwordSaving = ref(false)
const passwordError = ref('')

const selectedDeptId = computed(() =>
  route.query.deptId ? String(route.query.deptId) : ''
)
const includeDescendants = computed(() => route.query.includeDescendants !== 'false')
const keyword = computed(() => String(route.query.keyword || ''))
const status = computed(() => String(route.query.status || 'all'))
const primaryOnly = computed(
  () => route.query.primaryOnly === 'true' && Boolean(selectedDeptId.value)
)
const page = computed(() => Math.max(1, Number(route.query.page) || 1))
const size = computed(() =>
  [20, 50, 100].includes(Number(route.query.size)) ? Number(route.query.size) : 20
)

const selectedDept = computed(() => findDepartmentNode(tree.value, selectedDeptId.value))
const breadcrumb = computed(() => findDepartmentPath(tree.value, selectedDeptId.value))
const primaryDeptIds = computed(() =>
  selectedDept.value ? Array.from(collectDepartmentIds(selectedDept.value)) : []
)
const totalPeople = computed(() => tree.value[0]?.subtreePrimaryUserCount ?? 0)
const isRootSelected = computed(
  () => selectedDeptId.value === '0' || selectedDept.value?.parentId === null
)

const emptyTitle = computed(() => {
  if (keyword.value) return '没有匹配的用户'
  if (selectedDeptId.value) return '该部门暂无人员'
  return '还没有用户'
})

const emptyDescription = computed(() => {
  if (keyword.value) return '换个关键字或清空搜索条件后再试。'
  if (selectedDeptId.value) return '可以直接在当前部门下新建用户。'
  return '创建第一个用户后，人员会显示在这里。'
})

onMounted(async () => {
  await loadTree()
  await loadUsers()
})

onBeforeUnmount(() => {
  userAbortController?.abort()
})

watch(
  () => route.query,
  () => {
    if (treeLoaded.value) {
      loadUsers()
    }
  },
  { deep: true }
)

function isAuthError(error) {
  const statusCode = error?.response?.status
  return statusCode === 401 || statusCode === 503
}

async function loadTree() {
  treeLoading.value = true
  treeError.value = ''
  try {
    const response = await listDepartmentTree(includeArchived.value)
    tree.value = response.data.data || []
    if (selectedDeptId.value && !findDepartmentNode(tree.value, selectedDeptId.value)) {
      await replaceQuery({ deptId: undefined, primaryOnly: undefined, page: undefined })
    }
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      treeError.value = errorMessage(requestError)
    }
  } finally {
    treeLoading.value = false
    treeLoaded.value = true
  }
}

function buildUserParams() {
  const params = {
    page: page.value,
    size: size.value,
    includeDescendants: includeDescendants.value,
    archived: status.value === 'archived'
  }
  if (selectedDeptId.value) params.deptId = selectedDeptId.value
  if (keyword.value) params.keyword = keyword.value
  if (primaryOnly.value) params.primaryOnly = true
  if (status.value === 'enabled') params.enabled = true
  else if (status.value === 'disabled') params.enabled = false
  else if (status.value === 'locked') params.locked = true
  return params
}

async function loadUsers() {
  userAbortController?.abort()
  const controller = new AbortController()
  userAbortController = controller
  userLoading.value = true
  userError.value = ''
  try {
    const response = await listUsers(buildUserParams(), { signal: controller.signal })
    users.value = response.data.data?.items || []
    total.value = response.data.data?.total || 0
  } catch (requestError) {
    if (
      requestError?.code === 'ERR_CANCELED' ||
      requestError?.name === 'CanceledError' ||
      requestError?.name === 'AbortError'
    ) {
      return
    }
    if (!isAuthError(requestError)) {
      userError.value = errorMessage(requestError)
    }
  } finally {
    if (userAbortController === controller) {
      userLoading.value = false
    }
  }
}

function buildQuery(overrides = {}) {
  const query = {
    deptId: selectedDeptId.value || undefined,
    includeDescendants: includeDescendants.value ? undefined : 'false',
    keyword: keyword.value || undefined,
    status: status.value !== 'all' ? status.value : undefined,
    primaryOnly: primaryOnly.value ? 'true' : undefined,
    page: page.value > 1 ? String(page.value) : undefined,
    size: size.value !== 20 ? String(size.value) : undefined
  }
  for (const [key, value] of Object.entries(overrides)) {
    if (value === undefined || value === null || value === '') {
      delete query[key]
    } else {
      query[key] = String(value)
    }
  }
  return query
}

async function replaceQuery(overrides = {}, { push = false } = {}) {
  const location = { path: route.path, query: buildQuery(overrides) }
  if (push) {
    await router.push(location)
  } else {
    await router.replace(location)
  }
}

async function selectDepartment(node) {
  const overrides = {
    deptId: node ? String(node.id) : undefined,
    page: undefined
  }
  if (!node) {
    overrides.primaryOnly = undefined
  }
  await replaceQuery(overrides, { push: true })
}

async function handleFilterChange(filters) {
  await replaceQuery({
    keyword: filters.keyword || undefined,
    status: filters.status !== 'all' ? filters.status : undefined,
    includeDescendants: filters.includeDescendants ? undefined : 'false',
    primaryOnly: filters.primaryOnly && selectedDeptId.value ? 'true' : undefined,
    page: undefined
  })
}

async function handlePageChange(value) {
  await replaceQuery({ page: value > 1 ? value : undefined })
}

async function handleSizeChange(value) {
  await replaceQuery({ size: value !== 20 ? value : undefined, page: undefined })
}

async function toggleArchived(value) {
  includeArchived.value = Boolean(value)
  localStorage.setItem(ARCHIVED_KEY, includeArchived.value ? '1' : '0')
  await loadTree()
  await loadUsers()
}

async function refresh() {
  await loadTree()
  await loadUsers()
}

function openCreateRoot() {
  departmentMode.value = 'create'
  editingDepartment.value = null
  departmentParentId.value = '0'
  departmentError.value = ''
  departmentDrawerVisible.value = true
}

function openCreateChild(node) {
  departmentMode.value = 'create'
  editingDepartment.value = null
  departmentParentId.value = String(node.id)
  departmentError.value = ''
  departmentDrawerVisible.value = true
}

async function openEditDepartment(node) {
  departmentError.value = ''
  try {
    const response = await getDepartment(node.id)
    editingDepartment.value = response.data.data
    departmentMode.value = 'edit'
    departmentDrawerVisible.value = true
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

function resetDepartmentDrawer() {
  editingDepartment.value = null
  departmentError.value = ''
}

async function handleDepartmentSubmit(payload) {
  departmentSaving.value = true
  departmentError.value = ''
  try {
    if (departmentMode.value === 'create') {
      await createDepartment(payload)
    } else {
      await updateDepartment(editingDepartment.value.id, payload)
    }
    departmentDrawerVisible.value = false
    ElMessage.success('部门已保存')
    await loadTree()
    await loadUsers()
  } catch (requestError) {
    if (isAuthError(requestError)) {
      departmentDrawerVisible.value = false
      return
    }
    departmentError.value = errorMessage(requestError)
  } finally {
    departmentSaving.value = false
  }
}

function openMoveDepartment(node) {
  movingDepartment.value = node
  moveError.value = ''
  moveDialogVisible.value = true
}

function resetMoveDialog() {
  movingDepartment.value = null
  moveError.value = ''
}

async function handleMoveSubmit(parentId) {
  moveSaving.value = true
  moveError.value = ''
  try {
    await updateDepartment(movingDepartment.value.id, { parentId })
    moveDialogVisible.value = false
    ElMessage.success('部门已移动')
    await loadTree()
    await loadUsers()
  } catch (requestError) {
    if (isAuthError(requestError)) {
      moveDialogVisible.value = false
      return
    }
    moveError.value = errorMessage(requestError)
  } finally {
    moveSaving.value = false
  }
}

async function handleArchiveDepartment(node) {
  const confirmed = await confirmAction(
    `归档部门“${node.name}”？归档后编码仍保留，且部门下不能有子部门或关联用户。`,
    '归档部门'
  )
  if (!confirmed) return
  try {
    await archiveDepartment(node.id)
    ElMessage.success('部门已归档')
    if (selectedDeptId.value === String(node.id)) {
      await replaceQuery({ deptId: undefined, primaryOnly: undefined, page: undefined })
    }
    await loadTree()
    await loadUsers()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

function openCreateUser() {
  userMode.value = 'create'
  editingUser.value = null
  presetDeptId.value = selectedDeptId.value
  userFormError.value = ''
  userDrawerVisible.value = true
}

async function openEditUser(user) {
  userFormError.value = ''
  try {
    const response = await getUser(user.id)
    editingUser.value = response.data.data
    userMode.value = 'edit'
    userDrawerVisible.value = true
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

function resetUserDrawer() {
  editingUser.value = null
  userFormError.value = ''
}

async function handleUserSubmit(payload) {
  userSaving.value = true
  userFormError.value = ''
  try {
    if (userMode.value === 'create') {
      await createUser(payload)
    } else {
      await updateUser(editingUser.value.id, payload)
    }
    userDrawerVisible.value = false
    ElMessage.success('用户已保存')
    await loadUsers()
    await loadTree()
  } catch (requestError) {
    if (isAuthError(requestError)) {
      userDrawerVisible.value = false
      return
    }
    userFormError.value = errorMessage(requestError)
  } finally {
    userSaving.value = false
  }
}

async function handleToggleEnabled(user) {
  const next = !user.enabled
  if (!next) {
    const confirmed = await confirmAction(
      `禁用用户“${user.displayName || user.username}”？禁用后该用户的登录会话会立即失效。`,
      '禁用用户'
    )
    if (!confirmed) return
  }
  try {
    await setUserEnabled(user.id, next)
    ElMessage.success(next ? '用户已启用' : '用户已禁用')
    await loadUsers()
    await loadTree()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function handleToggleLocked(user) {
  const next = !user.locked
  if (next) {
    const confirmed = await confirmAction(
      `锁定用户“${user.displayName || user.username}”？锁定后该用户的登录会话会立即失效。`,
      '锁定用户'
    )
    if (!confirmed) return
  }
  try {
    await setUserLocked(user.id, next)
    ElMessage.success(next ? '用户已锁定' : '用户已解锁')
    await loadUsers()
    await loadTree()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function handleToggleArchived(user) {
  const next = !user.archived
  if (next) {
    const confirmed = await confirmAction(
      `归档用户“${user.displayName || user.username}”？归档后不能登录，但工号和资料会保留。`,
      '归档用户'
    )
    if (!confirmed) return
  }
  try {
    await setUserArchived(user.id, next)
    ElMessage.success(next ? '用户已归档' : '用户已恢复')
    await loadUsers()
    await loadTree()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function handleToggleCredential(user) {
  try {
    // 列表摘要不包含凭据状态，先取详情再决定切换方向，避免误停用。
    const response = await getUser(user.id)
    const next = !response.data.data.credentialEnabled
    await setUserCredentialEnabled(user.id, next)
    ElMessage.success(next ? '密码凭据已启用' : '密码凭据已停用')
    await loadUsers()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

async function handleUnlockAutoLock(user) {
  try {
    // 列表摘要不含锁定截止时间，先取详情确认确在自动锁定期内再解除。
    const response = await getUser(user.id)
    const detail = response.data.data || {}
    const deadline = detail.accountLockedDeadline == null ? null : Number(detail.accountLockedDeadline)
    const nowSeconds = Math.floor(Date.now() / 1000)
    if (deadline == null || deadline <= nowSeconds) {
      ElMessage.info('该用户没有处于自动锁定期')
      return
    }
    const confirmed = await confirmAction(
      `解除用户“${user.displayName || user.username}”的自动锁定？解除后其失败计数将清零，管理员锁定不受影响。`,
      '解除自动锁定'
    )
    if (!confirmed) return
    await unlockUserAutoLock(user.id)
    ElMessage.success('自动锁定已解除')
    await loadUsers()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

function openResetPassword(user) {
  passwordUser.value = user
  passwordError.value = ''
  passwordDialogVisible.value = true
}

function resetPasswordDialog() {
  passwordUser.value = null
  passwordError.value = ''
}

async function handleResetPassword(password) {
  passwordSaving.value = true
  passwordError.value = ''
  try {
    await resetUserPassword(passwordUser.value.id, password)
    passwordDialogVisible.value = false
    ElMessage.success('密码已重置')
  } catch (requestError) {
    if (isAuthError(requestError)) {
      passwordDialogVisible.value = false
      return
    }
    passwordError.value = errorMessage(requestError)
  } finally {
    passwordSaving.value = false
  }
}

async function confirmAction(message, title) {
  try {
    await ElMessageBox.confirm(message, title, {
      type: 'warning',
      confirmButtonText: '确认',
      cancelButtonText: '取消'
    })
    return true
  } catch {
    return false
  }
}
</script>
