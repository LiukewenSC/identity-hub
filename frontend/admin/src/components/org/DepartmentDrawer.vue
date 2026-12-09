<template>
  <el-drawer
    :model-value="modelValue"
    :title="mode === 'create' ? '新建部门' : '编辑部门'"
    size="460px"
    destroy-on-close
    @update:model-value="$emit('update:modelValue', $event)"
    @closed="$emit('cancel')"
  >
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      @submit.prevent="submit"
    >
      <el-alert
        v-if="error"
        class="department-drawer-error"
        :title="error"
        type="error"
        :closable="false"
        show-icon
      />

      <el-form-item label="部门编码" prop="deptCode">
        <el-input
          v-model="form.deptCode"
          :disabled="mode === 'edit'"
          placeholder="例如 D001"
        />
        <p class="admin-hint">创建后不可修改，OIDC / SAML 组织声明使用该值。</p>
      </el-form-item>

      <el-form-item label="部门名称" prop="name">
        <el-input v-model="form.name" placeholder="例如 研发部" />
      </el-form-item>

      <el-form-item label="父部门" prop="parentId">
        <el-tree-select
          v-model="form.parentId"
          :data="parentTree"
          :props="treeProps"
          :disabled="isRoot"
          check-strictly
          :render-after-expand="false"
          placeholder="选择父部门"
          style="width: 100%"
        />
        <p v-if="isRoot" class="admin-hint">根部门不可移动。</p>
      </el-form-item>

      <el-form-item label="排序">
        <el-input-number v-model="form.sortOrder" :min="0" :max="999999" controls-position="right" />
        <p class="admin-hint">数字越小越靠前；同级部门按排序值和 ID 稳定排列。</p>
      </el-form-item>
    </el-form>

    <template #footer>
      <div class="department-drawer-footer">
        <el-button @click="$emit('update:modelValue', false)">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">
          {{ saving ? '保存中...' : '保存' }}
        </el-button>
      </div>
    </template>
  </el-drawer>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import {
  cloneDepartmentTree,
  collectDepartmentIds,
  findDepartmentNode
} from '../../utils/departmentTree.js'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  mode: { type: String, default: 'create' },
  department: { type: Object, default: null },
  parentId: { type: String, default: '0' },
  departmentTree: { type: Array, default: () => [] },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['update:modelValue', 'submit', 'cancel'])

const formRef = ref(null)
const form = reactive({
  deptCode: '',
  name: '',
  parentId: '0',
  sortOrder: 0
})

const treeProps = {
  label: 'name',
  value: 'id',
  children: 'children',
  disabled: 'disabled'
}

const isRoot = computed(
  () => props.mode === 'edit' && String(props.department?.id) === '0'
)

const invalidIds = computed(() => {
  if (props.mode !== 'edit' || !props.department) {
    return new Set()
  }
  const node = findDepartmentNode(props.departmentTree, props.department.id)
  return collectDepartmentIds(node)
})

const parentTree = computed(() =>
  cloneDepartmentTree(
    props.departmentTree,
    (node) => Boolean(node.archived) || invalidIds.value.has(String(node.id))
  )
)

const rules = {
  deptCode: [{ required: true, message: '请输入部门编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入部门名称', trigger: 'blur' }],
  parentId: [{ required: true, message: '请选择父部门', trigger: 'change' }]
}

watch(
  () => [props.modelValue, props.department, props.parentId, props.mode],
  () => {
    if (!props.modelValue) return
    if (props.mode === 'edit' && props.department) {
      form.deptCode = props.department.deptCode || ''
      form.name = props.department.name || ''
      form.parentId = props.department.parentId ?? '0'
      form.sortOrder = props.department.sortOrder ?? 0
      return
    }
    form.deptCode = ''
    form.name = ''
    form.parentId = props.parentId ?? '0'
    form.sortOrder = 0
  },
  { immediate: true }
)

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  const payload = {
    name: form.name.trim(),
    parentId: isRoot.value ? null : form.parentId,
    sortOrder: form.sortOrder
  }
  if (props.mode === 'create') {
    payload.deptCode = form.deptCode.trim()
  }
  emit('submit', payload)
}
</script>

<style scoped>
.department-drawer-error {
  margin-bottom: 16px;
}

.department-drawer-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
