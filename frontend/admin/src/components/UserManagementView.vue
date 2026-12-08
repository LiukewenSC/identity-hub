<template>
  <div>
    <div v-if="error" class="admin-error">{{ error }}</div>

    <div class="admin-toolbar admin-toolbar-wrap">
      <div class="admin-filter-row">
        <input
          v-model="filters.keyword"
          class="admin-search"
          type="search"
          placeholder="工号 / 用户名 / 姓名 / 邮箱 / 手机号"
          @keyup.enter="applyFilters"
        />
        <select v-model="filters.deptId" class="admin-filter-select">
          <option :value="null">全部部门</option>
          <option v-for="dept in departments" :key="dept.id" :value="dept.id">
            {{ dept.deptCode }} · {{ dept.name }}
          </option>
        </select>
        <label class="admin-checkbox">
          <input v-model="filters.includeDescendants" type="checkbox" />
          <span>包含子部门</span>
        </label>
        <label class="admin-checkbox">
          <input v-model="filters.showArchived" type="checkbox" @change="applyFilters" />
          <span>只看归档</span>
        </label>
        <button class="admin-btn admin-btn-outline" :disabled="loading" @click="applyFilters">查询</button>
      </div>
      <div class="admin-filter-row">
        <button class="admin-btn admin-btn-outline" :disabled="loading" @click="loadUsers">刷新</button>
        <button class="admin-btn admin-btn-primary" @click="openCreate">新建用户</button>
      </div>
    </div>

    <div v-if="loading" class="admin-empty">加载中…</div>
    <div v-else-if="users.length === 0" class="admin-empty">没有匹配的用户。</div>
    <div v-else class="admin-table-wrap">
      <table class="admin-table">
        <thead>
          <tr>
            <th>工号</th>
            <th>用户</th>
            <th>联系方式</th>
            <th>主部门</th>
            <th>兼职</th>
            <th>状态</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="user in users" :key="user.id">
            <td><code>{{ user.employeeNo }}</code></td>
            <td>
              <strong>{{ user.displayName || user.username }}</strong>
              <div class="admin-sub">{{ user.username }}</div>
            </td>
            <td>
              <div>{{ user.email || '—' }}</div>
              <div class="admin-sub">{{ user.phone || '—' }}</div>
            </td>
            <td>
              <template v-if="user.primaryDeptCode">
                <code>{{ user.primaryDeptCode }}</code>
                <div class="admin-sub">{{ user.primaryDeptName }}</div>
              </template>
              <span v-else class="admin-sub">—</span>
            </td>
            <td>{{ user.partTimeDeptCount }}</td>
            <td>
              <span :class="['admin-badge', statusClass(user)]">{{ statusText(user) }}</span>
            </td>
            <td class="admin-actions">
              <button class="admin-btn admin-btn-small" @click="openEdit(user)">修改</button>
              <button class="admin-btn admin-btn-small" @click="toggleEnabled(user)">
                {{ user.enabled ? '禁用' : '启用' }}
              </button>
              <button class="admin-btn admin-btn-small" @click="toggleLocked(user)">
                {{ user.locked ? '解锁' : '锁定' }}
              </button>
              <button class="admin-btn admin-btn-small" @click="toggleArchived(user)">
                {{ user.archived ? '恢复' : '归档' }}
              </button>
              <button class="admin-btn admin-btn-small" @click="openPassword(user)">重置密码</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="admin-pagination">
      <button class="admin-btn admin-btn-small" :disabled="page <= 1 || loading" @click="changePage(-1)">上一页</button>
      <span class="admin-sub">第 {{ page }} 页 · 共 {{ total }} 条</span>
      <button class="admin-btn admin-btn-small" :disabled="page * size >= total || loading" @click="changePage(1)">
        下一页
      </button>
    </div>

    <div v-if="formVisible" class="admin-modal-backdrop" @click.self="closeForm">
      <div class="admin-modal admin-modal-wide">
        <div class="admin-modal-header">
          <h2>{{ mode === 'create' ? '新建用户' : '修改用户' }}</h2>
          <button class="admin-close" type="button" @click="closeForm">×</button>
        </div>
        <UserForm
          :user="editingUser"
          :departments="departments"
          :mode="mode"
          :saving="saving"
          :error="formError"
          @submit="save"
          @cancel="closeForm"
        />
      </div>
    </div>

    <div v-if="passwordVisible" class="admin-modal-backdrop" @click.self="closePassword">
      <div class="admin-modal">
        <div class="admin-modal-header">
          <h2>重置密码</h2>
          <button class="admin-close" type="button" @click="closePassword">×</button>
        </div>
        <form class="admin-form" @submit.prevent="savePassword">
          <div v-if="passwordError" class="admin-error">{{ passwordError }}</div>
          <div class="admin-field">
            <label for="reset-password">新密码</label>
            <input
              id="reset-password"
              v-model="password"
              type="password"
              autocomplete="new-password"
              placeholder="输入新密码"
            />
            <p class="admin-hint">密码只保存哈希，保存后不会回显。</p>
          </div>
          <div class="admin-form-actions">
            <button type="button" class="admin-btn admin-btn-outline" @click="closePassword">取消</button>
            <button type="submit" class="admin-btn admin-btn-primary" :disabled="savingPassword || !password.trim()">
              {{ savingPassword ? '保存中…' : '保存' }}
            </button>
          </div>
        </form>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import UserForm from './UserForm.vue'
import {
  createUser,
  errorMessage,
  getUser,
  listDepartments,
  listUsers,
  resetUserPassword,
  setUserArchived,
  setUserEnabled,
  setUserLocked,
  updateUser
} from '../api.js'

const emit = defineEmits(['auth-error'])

const users = ref([])
const departments = ref([])
const loading = ref(false)
const error = ref('')
const page = ref(1)
const size = ref(20)
const total = ref(0)
const filters = reactive({
  keyword: '',
  deptId: null,
  includeDescendants: true,
  showArchived: false
})

const formVisible = ref(false)
const mode = ref('create')
const editingUser = ref(null)
const saving = ref(false)
const formError = ref('')

const passwordVisible = ref(false)
const passwordUser = ref(null)
const password = ref('')
const passwordError = ref('')
const savingPassword = ref(false)

onMounted(() => {
  loadDepartments()
  loadUsers()
})

async function loadDepartments() {
  try {
    const response = await listDepartments(false)
    departments.value = response.data.data || []
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function loadUsers() {
  loading.value = true
  error.value = ''
  try {
    const params = {
      keyword: filters.keyword.trim() || undefined,
      deptId: filters.deptId ?? undefined,
      includeDescendants: filters.includeDescendants,
      archived: filters.showArchived,
      page: page.value,
      size: size.value
    }
    const response = await listUsers(params)
    users.value = response.data.data?.items || []
    total.value = response.data.data?.total || 0
  } catch (requestError) {
    handleApiError(requestError)
  } finally {
    loading.value = false
  }
}

function handleApiError(requestError) {
  const status = requestError?.response?.status
  if (status === 401 || status === 503) {
    emit('auth-error', requestError)
    return
  }
  error.value = errorMessage(requestError)
}

function applyFilters() {
  page.value = 1
  loadUsers()
}

function changePage(delta) {
  page.value += delta
  loadUsers()
}

function openCreate() {
  mode.value = 'create'
  editingUser.value = null
  formError.value = ''
  formVisible.value = true
}

async function openEdit(user) {
  formError.value = ''
  try {
    const response = await getUser(user.id)
    editingUser.value = response.data.data
    mode.value = 'edit'
    formVisible.value = true
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function closeForm() {
  formVisible.value = false
  editingUser.value = null
  formError.value = ''
}

async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (mode.value === 'create') {
      await createUser(payload)
    } else {
      await updateUser(editingUser.value.id, payload)
    }
    closeForm()
    await loadUsers()
  } catch (requestError) {
    if (!handleFormError(requestError)) {
      formError.value = errorMessage(requestError)
    }
  } finally {
    saving.value = false
  }
}

async function toggleEnabled(user) {
  try {
    await setUserEnabled(user.id, !user.enabled)
    await loadUsers()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function toggleLocked(user) {
  try {
    await setUserLocked(user.id, !user.locked)
    await loadUsers()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function toggleArchived(user) {
  if (!user.archived && !window.confirm(`归档用户 ${user.employeeNo}？归档后不能登录，但工号和资料会保留。`)) {
    return
  }
  try {
    await setUserArchived(user.id, !user.archived)
    await loadUsers()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function openPassword(user) {
  passwordUser.value = user
  password.value = ''
  passwordError.value = ''
  passwordVisible.value = true
}

function closePassword() {
  passwordVisible.value = false
  passwordUser.value = null
  password.value = ''
  passwordError.value = ''
}

async function savePassword() {
  savingPassword.value = true
  passwordError.value = ''
  try {
    await resetUserPassword(passwordUser.value.id, password.value)
    closePassword()
    await loadUsers()
  } catch (requestError) {
    if (!handleFormError(requestError)) {
      passwordError.value = errorMessage(requestError)
    }
  } finally {
    savingPassword.value = false
  }
}

function handleFormError(requestError) {
  const status = requestError?.response?.status
  if (status === 401 || status === 503) {
    emit('auth-error', requestError)
    return true
  }
  return false
}

function statusText(user) {
  if (user.archived) return '归档'
  if (user.locked) return '锁定'
  return user.enabled ? '启用' : '禁用'
}

function statusClass(user) {
  if (user.archived) return 'admin-badge-archived'
  if (user.locked) return 'admin-badge-warn'
  return user.enabled ? 'admin-badge-on' : 'admin-badge-off'
}
</script>
