<template>
  <el-dialog
    :model-value="modelValue"
    title="移动部门"
    width="460px"
    destroy-on-close
    @update:model-value="$emit('update:modelValue', $event)"
    @closed="$emit('cancel')"
  >
    <p class="move-dialog-tip">
      将 <strong>{{ department?.name }}</strong> 移动到新的父部门下；目标不能是自身、后代或已归档部门。
    </p>

    <el-alert
      v-if="error"
      class="move-dialog-error"
      :title="error"
      type="error"
      :closable="false"
      show-icon
    />

    <el-tree-select
      v-model="parentId"
      :data="targetTree"
      :props="treeProps"
      check-strictly
      :render-after-expand="false"
      placeholder="选择新的父部门"
      style="width: 100%"
    />

    <template #footer>
      <el-button @click="$emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" :disabled="!parentId" @click="submit">
        {{ saving ? '移动中...' : '确认移动' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import {
  cloneDepartmentTree,
  collectDepartmentIds,
  findDepartmentNode
} from '../../utils/departmentTree.js'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  department: { type: Object, default: null },
  departmentTree: { type: Array, default: () => [] },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['update:modelValue', 'submit', 'cancel'])

const parentId = ref('')

const treeProps = {
  label: 'name',
  value: 'id',
  children: 'children',
  disabled: 'disabled'
}

const invalidIds = computed(() => {
  const node = findDepartmentNode(props.departmentTree, props.department?.id)
  return collectDepartmentIds(node)
})

const targetTree = computed(() =>
  cloneDepartmentTree(
    props.departmentTree,
    (node) => Boolean(node.archived) || invalidIds.value.has(String(node.id))
  )
)

watch(
  () => [props.modelValue, props.department],
  () => {
    if (props.modelValue) {
      parentId.value = ''
    }
  },
  { immediate: true }
)

function submit() {
  if (!parentId.value) return
  emit('submit', parentId.value)
}
</script>

<style scoped>
.move-dialog-tip {
  margin: 0 0 16px;
  color: var(--admin-text-secondary);
  font-size: 13px;
}

.move-dialog-error {
  margin-bottom: 14px;
}
</style>
