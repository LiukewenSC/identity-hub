<template>
  <div class="admin-empty-state">
    <div class="admin-empty-state-icon">
      <el-icon :size="24"><DocumentRemove /></el-icon>
    </div>
    <h3>{{ title }}</h3>
    <p v-if="description">{{ description }}</p>
    <div v-if="$slots.default" class="admin-empty-state-actions">
      <slot />
    </div>
  </div>
</template>

<script setup>
import { DocumentRemove } from '@element-plus/icons-vue'

defineProps({
  title: { type: String, default: '暂无数据' },
  description: { type: String, default: '' }
})
</script>

<style scoped>
.admin-empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 48px 20px;
  text-align: center;
}

.admin-empty-state-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 48px;
  height: 48px;
  margin-bottom: 12px;
  border-radius: 14px;
  color: var(--admin-text-tertiary);
  background: var(--admin-surface-muted);
}

.admin-empty-state h3 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.admin-empty-state p {
  max-width: 360px;
  margin: 6px 0 0;
  color: var(--admin-text-secondary);
  font-size: 12px;
}

.admin-empty-state-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 16px;
}
</style>
