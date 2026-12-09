<template>
  <div class="org-content-filters">
    <div class="admin-filters">
      <el-input
        v-model="keywordDraft"
        class="admin-search"
        clearable
        placeholder="搜索姓名 / 工号 / 用户名 / 邮箱 / 手机号"
        :prefix-icon="Search"
        @keyup.enter="apply"
        @clear="apply"
        @blur="applyIfChanged"
      />
      <el-select
        :model-value="status"
        style="width: 118px"
        @change="changeStatus"
      >
        <el-option label="全部状态" value="all" />
        <el-option label="启用" value="enabled" />
        <el-option label="禁用" value="disabled" />
        <el-option label="锁定" value="locked" />
        <el-option label="归档" value="archived" />
      </el-select>
      <el-checkbox
        :model-value="includeDescendants"
        @change="changeIncludeDescendants"
      >
        含下级
      </el-checkbox>
      <el-checkbox
        v-if="selectedDeptId"
        :model-value="primaryOnly"
        @change="changePrimaryOnly"
      >
        仅主部门
      </el-checkbox>
      <el-button :disabled="loading" @click="apply">查询</el-button>
    </div>
  </div>
</template>

<script setup>
import { ref, watch } from 'vue'
import { Search } from '@element-plus/icons-vue'

const props = defineProps({
  keyword: { type: String, default: '' },
  status: { type: String, default: 'all' },
  includeDescendants: { type: Boolean, default: true },
  primaryOnly: { type: Boolean, default: false },
  selectedDeptId: { type: String, default: '' },
  loading: { type: Boolean, default: false }
})

const emit = defineEmits(['change'])
const keywordDraft = ref(props.keyword)
let lastAppliedKeyword = props.keyword

watch(
  () => props.keyword,
  (value) => {
    keywordDraft.value = value
    lastAppliedKeyword = value
  }
)

function emitChange(patch = {}) {
  emit('change', {
    keyword: keywordDraft.value.trim(),
    status: props.status,
    includeDescendants: props.includeDescendants,
    primaryOnly: props.primaryOnly,
    ...patch
  })
}

function apply() {
  lastAppliedKeyword = keywordDraft.value.trim()
  emitChange()
}

function applyIfChanged() {
  const next = keywordDraft.value.trim()
  if (next !== lastAppliedKeyword) {
    apply()
  }
}

function changeStatus(value) {
  emitChange({ status: value })
}

function changeIncludeDescendants(value) {
  emitChange({ includeDescendants: value })
}

function changePrimaryOnly(value) {
  emitChange({ primaryOnly: value })
}
</script>
