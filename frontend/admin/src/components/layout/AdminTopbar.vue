<template>
  <header class="admin-topbar">
    <div class="admin-topbar-left">
      <el-button
        class="admin-topbar-icon-btn admin-topbar-mobile-btn"
        text
        :aria-label="collapsed ? '展开侧栏' : '收起侧栏'"
        @click="$emit('toggle-mobile')"
      >
        <el-icon><Menu /></el-icon>
      </el-button>
      <el-button
        class="admin-topbar-icon-btn admin-topbar-collapse-btn"
        text
        :aria-label="collapsed ? '展开侧栏' : '收起侧栏'"
        @click="$emit('toggle-collapse')"
      >
        <el-icon>
          <Expand v-if="collapsed" />
          <Fold v-else />
        </el-icon>
      </el-button>

      <span class="admin-topbar-crumb">{{ groupLabel }}</span>
      <span class="admin-topbar-crumb">/</span>
      <span class="admin-topbar-title">{{ titleLabel }}</span>
    </div>

    <div class="admin-topbar-right">
      <span v-if="operatorName" class="admin-topbar-status">{{ operatorName }}</span>
      <el-button text @click="$emit('logout')">
        <el-icon><SwitchButton /></el-icon>
        <span>退出</span>
      </el-button>
    </div>
  </header>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Expand, Fold, Menu, SwitchButton } from '@element-plus/icons-vue'

defineProps({
  collapsed: { type: Boolean, default: false },
  operatorName: { type: String, default: '' }
})

defineEmits(['toggle-collapse', 'toggle-mobile', 'logout'])

const route = useRoute()
const titleLabel = computed(() => route.meta.title || '管理面')
const groupLabel = computed(() => route.meta.group || 'Identity Hub')
</script>

<style scoped>
.admin-topbar-icon-btn {
  width: 30px;
  height: 30px;
  padding: 0;
  color: var(--admin-text-secondary);
}

.admin-topbar-icon-btn:hover {
  color: var(--admin-text);
  background: var(--admin-surface-muted);
}

.admin-topbar-mobile-btn {
  display: none !important;
}

.admin-topbar-collapse-btn {
  display: inline-flex;
}

@media (max-width: 960px) {
  .admin-topbar-mobile-btn {
    display: inline-flex !important;
  }

  .admin-topbar-collapse-btn {
    display: none;
  }
}
</style>
