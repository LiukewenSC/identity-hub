<template>
  <div>
    <AdminPageHeader :title="title" :description="description">
      <template #actions>
        <el-button @click="$emit('back')">
          <el-icon><ArrowLeft /></el-icon>
          <span>{{ backText }}</span>
        </el-button>
        <el-button v-if="refreshable" :loading="loading" @click="$emit('refresh')">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
        <span v-if="enabled !== undefined" class="instance-detail-switch" :title="enabledHint || ''">
          <span class="admin-secondary-text">启用</span>
          <el-switch
            :model-value="enabled"
            :disabled="enabledDisabled"
            @change="$emit('toggle-enabled', $event)"
          />
        </span>
        <el-dropdown v-if="deletable" trigger="click" @command="handleCommand">
          <el-button>
            更多
            <el-icon><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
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

    <div class="instance-detail-content">
      <div v-if="facts.length" class="admin-card">
        <div class="admin-card-body">
          <div class="instance-facts-grid">
            <div v-for="fact in facts" :key="fact.label">
              <span class="instance-fact-label">{{ fact.label }}</span>
              <span class="instance-fact-value">{{ fact.value }}</span>
            </div>
          </div>
        </div>
      </div>
      <slot />
    </div>
  </div>
</template>

<script setup>
import { ArrowDown, ArrowLeft, Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../layout/AdminPageHeader.vue'

defineProps({
  title: { type: String, required: true },
  description: { type: String, default: '' },
  backText: { type: String, default: '返回' },
  facts: { type: Array, default: () => [] },
  enabled: { type: Boolean, default: undefined },
  enabledDisabled: { type: Boolean, default: false },
  enabledHint: { type: String, default: '' },
  deletable: { type: Boolean, default: false },
  refreshable: { type: Boolean, default: false },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['back', 'refresh', 'toggle-enabled', 'delete'])

function handleCommand(command) {
  if (command === 'delete') emit('delete')
}
</script>

<style scoped>
.instance-detail-switch {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
</style>
