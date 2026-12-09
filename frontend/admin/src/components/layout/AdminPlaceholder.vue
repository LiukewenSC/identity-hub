<template>
  <div class="admin-placeholder">
    <div class="admin-placeholder-card admin-card">
      <div class="admin-placeholder-icon">
        <el-icon :size="26"><Tools /></el-icon>
      </div>
      <div class="admin-placeholder-body">
        <div class="admin-placeholder-title-row">
          <h1 class="admin-page-title">{{ title }}</h1>
          <el-tag type="info" effect="plain" round>规划中</el-tag>
        </div>
        <p class="admin-page-description">{{ description }}</p>
        <div v-if="plannedFeatures.length" class="admin-placeholder-features">
          <p class="admin-placeholder-features-title">后续将提供</p>
          <ul>
            <li v-for="feature in plannedFeatures" :key="feature">{{ feature }}</li>
          </ul>
        </div>
        <p class="admin-placeholder-hint">该能力尚未实现，当前页面不展示任何业务数据。</p>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Tools } from '@element-plus/icons-vue'
import { findMenuByPath } from '../../menu.js'

const route = useRoute()

const title = computed(() => route.meta.title || '规划中')
const menu = computed(() => findMenuByPath(route.path)?.item || null)
const description = computed(() => menu.value?.description || '该能力正在规划中。')
const plannedFeatures = computed(() => menu.value?.plannedFeatures || [])
</script>

<style scoped>
.admin-placeholder {
  display: flex;
  justify-content: center;
}

.admin-placeholder-card {
  display: flex;
  gap: 18px;
  width: min(720px, 100%);
  padding: 28px;
}

.admin-placeholder-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 52px;
  flex: 0 0 52px;
  border-radius: 14px;
  color: var(--admin-primary);
  background: var(--admin-primary-soft);
}

.admin-placeholder-body {
  min-width: 0;
}

.admin-placeholder-title-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.admin-placeholder-features {
  margin-top: 18px;
  padding: 14px 16px;
  border-radius: var(--admin-radius-md);
  background: var(--admin-surface-muted);
}

.admin-placeholder-features-title {
  margin: 0 0 8px;
  color: var(--admin-text-secondary);
  font-size: 12px;
  font-weight: 600;
}

.admin-placeholder-features ul {
  margin: 0;
  padding-left: 18px;
  color: var(--admin-text-secondary);
  font-size: 13px;
}

.admin-placeholder-features li + li {
  margin-top: 4px;
}

.admin-placeholder-hint {
  margin: 16px 0 0;
  color: var(--admin-text-tertiary);
  font-size: 12px;
}
</style>
