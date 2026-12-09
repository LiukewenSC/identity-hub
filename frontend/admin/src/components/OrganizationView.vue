<template>
  <div>
    <div v-if="error" class="admin-error">{{ error }}</div>

    <div class="admin-toolbar admin-toolbar-wrap">
      <div class="admin-filter-row">
        <label class="admin-checkbox">
          <input v-model="includeArchived" type="checkbox" @change="loadAll" />
          <span>包含已归档部门</span>
        </label>
        <button class="admin-btn admin-btn-outline" :disabled="loading" @click="loadAll">刷新</button>
      </div>
      <button class="admin-btn admin-btn-primary" @click="openCreate(0)">新建根下部门</button>
    </div>

    <div v-if="loading" class="admin-empty">加载中…</div>
    <div v-else-if="tree.length === 0" class="admin-empty">没有组织机构数据。</div>
    <ul v-else class="admin-tree">
      <DepartmentTreeNode
        v-for="node in tree"
        :key="node.id"
        :node="node"
        @create-child="openCreate"
        @edit="openEdit"
        @archive="archive"
      />
    </ul>

    <div v-if="formVisible" class="admin-modal-backdrop" @click.self="closeForm">
      <div class="admin-modal admin-modal-wide">
        <div class="admin-modal-header">
          <h2>{{ mode === 'create' ? '新建部门' : '修改部门' }}</h2>
          <button class="admin-close" type="button" @click="closeForm">×</button>
        </div>
        <DepartmentForm
          :department="editingDepartment"
          :departments="departments"
          :mode="mode"
          :parent-id="parentId"
          :saving="saving"
          :error="formError"
          @submit="save"
          @cancel="closeForm"
        />
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import DepartmentForm from './DepartmentForm.vue'
import DepartmentTreeNode from './DepartmentTreeNode.vue'
import {
  archiveDepartment,
  createDepartment,
  errorMessage,
  getDepartment,
  listDepartments,
  listDepartmentTree,
  updateDepartment
} from '../api.js'

const emit = defineEmits(['auth-error'])

const tree = ref([])
const departments = ref([])
const includeArchived = ref(false)
const loading = ref(false)
const error = ref('')

const formVisible = ref(false)
const mode = ref('create')
const editingDepartment = ref(null)
const parentId = ref('0')
const saving = ref(false)
const formError = ref('')

onMounted(loadAll)

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const [treeResponse, listResponse] = await Promise.all([
      listDepartmentTree(includeArchived.value),
      listDepartments(includeArchived.value)
    ])
    tree.value = treeResponse.data.data || []
    departments.value = listResponse.data.data || []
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

function openCreate(parent) {
  mode.value = 'create'
  editingDepartment.value = null
  parentId.value = parent?.id ?? '0'
  formError.value = ''
  formVisible.value = true
}

async function openEdit(node) {
  formError.value = ''
  try {
    const response = await getDepartment(node.id)
    editingDepartment.value = response.data.data
    parentId.value = editingDepartment.value.parentId ?? '0'
    mode.value = 'edit'
    formVisible.value = true
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function closeForm() {
  formVisible.value = false
  editingDepartment.value = null
  formError.value = ''
}

async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (mode.value === 'create') {
      await createDepartment(payload)
    } else {
      await updateDepartment(editingDepartment.value.id, payload)
    }
    closeForm()
    await loadAll()
  } catch (requestError) {
    if (!handleFormError(requestError)) {
      formError.value = errorMessage(requestError)
    }
  } finally {
    saving.value = false
  }
}

async function archive(node) {
  if (!window.confirm(`归档部门 ${node.deptCode} · ${node.name}？归档后编码仍会保留。`)) {
    return
  }
  try {
    await archiveDepartment(node.id)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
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
</script>
