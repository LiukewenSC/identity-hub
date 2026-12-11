<template>
  <el-form-item label="主体类型">
    <el-select :model-value="selection.subjectType" @update:model-value="(v) => patch({ subjectType: v })">
      <el-option label="角色" value="ROLE" :disabled="roleDisabled" />
      <template v-if="!onlyRole">
        <el-option label="用户" value="USER" />
        <el-option label="机构" value="DEPT" />
        <el-option label="上级机构" value="RELATIONDEPT" />
        <el-option label="机构 + 角色" value="DEPT_ROLE" :disabled="roleDisabled" />
      </template>
    </el-select>
  </el-form-item>
  <el-form-item
    v-if="selection.subjectType === 'ROLE' || selection.subjectType === 'DEPT_ROLE'"
    label="角色"
  >
    <el-select
      :model-value="selection.roleId"
      filterable
      placeholder="选择角色"
      @update:model-value="(v) => patch({ roleId: v })"
    >
      <el-option v-for="role in roles" :key="role.id" :label="role.name" :value="String(role.id)" />
    </el-select>
  </el-form-item>
  <el-form-item v-if="selection.subjectType === 'USER'" label="用户">
    <el-select
      :model-value="selection.userId"
      filterable
      placeholder="选择用户"
      @update:model-value="(v) => patch({ userId: v })"
    >
      <el-option
        v-for="user in users"
        :key="user.id"
        :label="`${user.displayName} (${user.employeeNo})`"
        :value="String(user.id)"
      />
    </el-select>
  </el-form-item>
  <el-form-item
    v-if="['DEPT', 'RELATIONDEPT', 'DEPT_ROLE'].includes(selection.subjectType)"
    label="机构"
  >
    <el-select
      :model-value="selection.deptId"
      filterable
      placeholder="选择机构"
      @update:model-value="(v) => patch({ deptId: v })"
    >
      <el-option
        v-for="dept in departments"
        :key="dept.id"
        :label="`${dept.name} (${dept.deptCode})`"
        :value="String(dept.id)"
      />
    </el-select>
  </el-form-item>
  <el-alert
    v-if="roleDisabled"
    class="admin-page-alert"
    title="未绑定权限系统时不能选择角色型主体；请先在应用实例中绑定权限系统。"
    type="warning"
    :closable="false"
    show-icon
  />
  <el-form-item v-if="showPreview" label="主体表达式">
    <code class="permission-subject-preview">{{ preview || '—' }}</code>
  </el-form-item>
</template>

<script setup>
import { computed } from 'vue'
import { buildSubjectExpression } from './subjectExpression.js'

const props = defineProps({
  modelValue: { type: Object, required: true },
  roles: { type: Array, default: () => [] },
  users: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  systemCode: { type: String, default: '' },
  roleDisabled: { type: Boolean, default: false },
  onlyRole: { type: Boolean, default: false },
  showPreview: { type: Boolean, default: true }
})

const emit = defineEmits(['update:modelValue'])

const selection = computed(() => props.modelValue)

function patch(partial) {
  emit('update:modelValue', { ...props.modelValue, ...partial })
}

const preview = computed(() => buildSubjectExpression(props.modelValue, {
  roles: props.roles,
  users: props.users,
  departments: props.departments,
  systemCode: props.systemCode
}))
</script>
