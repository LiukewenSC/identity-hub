<template>
  <form class="admin-form" @submit.prevent="submit">
    <div v-if="error" class="admin-error">{{ error }}</div>

    <div class="admin-field">
      <label for="dept-code">部门编码 <span class="admin-required">*</span></label>
      <input
        id="dept-code"
        v-model="form.deptCode"
        type="text"
        :readonly="mode === 'edit'"
        placeholder="例如 D001"
      />
      <p class="admin-hint">创建后不可修改，OIDC / SAML 组织声明使用该值。</p>
    </div>

    <div class="admin-field">
      <label for="dept-name">部门名称 <span class="admin-required">*</span></label>
      <input id="dept-name" v-model="form.name" type="text" placeholder="例如 研发部" />
    </div>

    <div class="admin-field">
      <label for="dept-parent">父部门</label>
      <select id="dept-parent" v-model="form.parentId" :disabled="isRoot">
        <option value="0">根组织</option>
        <option
          v-for="dept in parentOptions"
          :key="dept.id"
          :value="dept.id"
        >
          {{ dept.deptCode }} · {{ dept.name }}
        </option>
      </select>
      <p v-if="isRoot" class="admin-hint">根部门不可移动。</p>
    </div>

    <div class="admin-field">
      <label for="dept-sort">排序</label>
      <input id="dept-sort" v-model.number="form.sortOrder" type="number" />
    </div>

    <div class="admin-form-actions">
      <button type="button" class="admin-btn admin-btn-outline" @click="$emit('cancel')">取消</button>
      <button type="submit" class="admin-btn admin-btn-primary" :disabled="saving || !canSave">
        {{ saving ? '保存中…' : '保存' }}
      </button>
    </div>
  </form>
</template>

<script setup>
import { computed, reactive, watch } from 'vue'

const props = defineProps({
  department: { type: Object, default: null },
  departments: { type: Array, default: () => [] },
  mode: { type: String, default: 'create' },
  parentId: { type: String, default: '0' },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['submit', 'cancel'])

const form = reactive({
  deptCode: '',
  name: '',
  parentId: '0',
  sortOrder: 0
})

const isRoot = computed(() => props.mode === 'edit' && String(props.department?.id) === '0')

const parentOptions = computed(() =>
  props.departments.filter((dept) => dept.id !== props.department?.id)
)

const canSave = computed(() =>
  (props.mode === 'edit' || form.deptCode.trim() !== '') && form.name.trim() !== ''
)

watch(() => props.department, (department) => {
  if (!department) {
    form.deptCode = ''
    form.name = ''
    form.parentId = props.parentId ?? '0'
    form.sortOrder = 0
    return
  }
  form.deptCode = department.deptCode || ''
  form.name = department.name || ''
  form.parentId = department.parentId ?? '0'
  form.sortOrder = department.sortOrder ?? 0
}, { immediate: true })

function submit() {
  if (!canSave.value) return
  const payload = {
    name: form.name.trim(),
    parentId: form.parentId,
    sortOrder: form.sortOrder
  }
  if (props.mode === 'create') {
    payload.deptCode = form.deptCode.trim()
  }
  emit('submit', payload)
}
</script>
