<template>
  <div>
    <AdminPageHeader
      title="权限系统"
      description="权限系统是角色、功能资源和菜单的顶层授权域；应用实例绑定权限系统后获得独立授权边界。"
    >
      <template #actions>
        <el-button :loading="loading" @click="loadAll">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
        <el-button v-if="hasOperation('authz-permission-system', 'create')" type="primary" @click="openCreate">
          <el-icon><Plus /></el-icon>
          <span>新建权限系统</span>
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
      <el-table v-loading="loading" :data="systems" row-key="id">
        <el-table-column label="权限系统" min-width="240">
          <template #default="{ row }">
            <div class="admin-primary-cell">
              <button type="button" class="permission-system-name" @click="enterSystem(row)">
                {{ row.name }}
              </button>
              <span class="admin-secondary-text">{{ row.code }}</span>
              <div class="admin-inline-tags">
                <el-tag v-if="row.builtin" type="primary" size="small" round>内置</el-tag>
                <el-tag :type="row.enabled ? 'success' : 'info'" size="small" round>
                  {{ row.enabled ? '启用' : '禁用' }}
                </el-tag>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="描述" min-width="280">
          <template #default="{ row }">
            <span v-if="row.description">{{ row.description }}</span>
            <span v-else class="admin-secondary-text">—</span>
          </template>
        </el-table-column>

        <el-table-column label="更新时间" width="170">
          <template #default="{ row }">
            <span class="admin-secondary-text">{{ formatTime(row.updatedAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="260" fixed="right" align="right">
          <template #default="{ row }">
            <div class="admin-actions">
              <el-button link type="primary" size="small" @click="enterSystem(row)">
                进入管理
              </el-button>
              <el-button v-if="hasOperation('authz-permission-system', 'update')" link size="small" @click="openEdit(row)">编辑</el-button>
              <el-button v-if="!row.builtin && hasOperation('authz-permission-system', 'enable')" link size="small" @click="toggle(row)">
                {{ row.enabled ? '禁用' : '启用' }}
              </el-button>
              <el-button v-if="!row.builtin && hasOperation('authz-permission-system', 'delete')" link type="danger" size="small" @click="remove(row)">
                删除
              </el-button>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <EmptyState
            title="还没有权限系统"
            description="内置权限系统 identity-hub 由宿主使用；外部应用接入时创建独立权限系统。"
          >
            <el-button v-if="hasOperation('authz-permission-system', 'create')" type="primary" @click="openCreate">新建权限系统</el-button>
          </EmptyState>
        </template>
      </el-table>
    </div>

    <el-dialog
      v-model="formVisible"
      :title="mode === 'create' ? '新建权限系统' : '修改权限系统'"
      width="520px"
      destroy-on-close
    >
      <el-alert v-if="formError" :title="formError" type="error" :closable="false" show-icon />
      <el-form class="permission-form" label-width="90px">
        <el-form-item label="code">
          <el-input
            v-model="form.code"
            :disabled="mode === 'edit'"
            maxlength="64"
            placeholder="全局唯一，不允许包含冒号"
          />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="form.name" maxlength="128" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { hasOperation } from '../permissions.js'
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import EmptyState from '../components/common/EmptyState.vue'
import {
  createPermissionSystem,
  deletePermissionSystem,
  errorMessage,
  listPermissionSystems,
  setPermissionSystemEnabled,
  updatePermissionSystem
} from '../api.js'

const router = useRouter()

const systems = ref([])
const loading = ref(false)
const error = ref('')

const formVisible = ref(false)
const mode = ref('create')
const form = ref({ id: '', code: '', name: '', description: '' })
const formError = ref('')
const saving = ref(false)

onMounted(loadAll)

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const response = await listPermissionSystems()
    systems.value = response.data.data || []
  } catch (requestError) {
    if (!isAuthError(requestError)) error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
}

function isAuthError(requestError) {
  const status = requestError?.response?.status
  return status === 401 || status === 503
}

function formatTime(value) {
  if (!value) return '—'
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

function enterSystem(system) {
  router.push({
    name: 'authorization-permission-system',
    params: { systemId: String(system.id) }
  })
}

function openCreate() {
  mode.value = 'create'
  form.value = { id: '', code: '', name: '', description: '' }
  formError.value = ''
  formVisible.value = true
}

function openEdit(system) {
  mode.value = 'edit'
  form.value = {
    id: String(system.id),
    code: system.code,
    name: system.name,
    description: system.description || ''
  }
  formError.value = ''
  formVisible.value = true
}

async function save() {
  formError.value = ''
  saving.value = true
  try {
    if (mode.value === 'create') {
      const response = await createPermissionSystem({
        code: form.value.code,
        name: form.value.name,
        description: form.value.description
      })
      formVisible.value = false
      ElMessage.success('权限系统已创建')
      await loadAll()
      enterSystem(response.data.data)
    } else {
      await updatePermissionSystem(form.value.id, {
        name: form.value.name,
        description: form.value.description
      })
      formVisible.value = false
      ElMessage.success('权限系统已保存')
      await loadAll()
    }
  } catch (requestError) {
    if (!isAuthError(requestError)) formError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function toggle(system) {
  try {
    await setPermissionSystemEnabled(system.id, !system.enabled)
    ElMessage.success(system.enabled ? '权限系统已禁用' : '权限系统已启用')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
  }
}

async function remove(system) {
  try {
    await ElMessageBox.confirm(
      `删除权限系统“${system.name}”？仍被应用或授权数据引用时会被拒绝。`,
      '删除权限系统',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deletePermissionSystem(system.id)
    ElMessage.success('权限系统已删除')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
  }
}
</script>

<style scoped>
.permission-system-name {
  padding: 0;
  border: none;
  color: var(--admin-text);
  background: none;
  font: inherit;
  font-weight: 600;
  text-align: left;
  cursor: pointer;
}

.permission-system-name:hover {
  color: var(--admin-primary);
}

.permission-form {
  margin-top: 8px;
}
</style>
