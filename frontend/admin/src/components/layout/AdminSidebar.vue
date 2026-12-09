<template>
  <aside class="admin-sidebar">
    <div class="admin-brand">
      <span class="admin-brand-mark">IH</span>
      <span class="admin-brand-text">
        <span class="admin-brand-title">Identity Hub</span>
        <span class="admin-brand-subtitle">管理面</span>
      </span>
    </div>

    <nav class="admin-sidebar-menu" aria-label="主导航">
      <el-menu
        :default-active="activePath"
        :collapse="collapsed"
        :default-openeds="groupKeys"
        :unique-opened="false"
        router
        @select="$emit('navigate')"
      >
        <el-sub-menu v-for="group in menuGroups" :key="group.key" :index="group.key">
          <template #title>
            <el-icon><component :is="group.icon" /></el-icon>
            <span>{{ group.title }}</span>
          </template>
          <el-menu-item v-for="item in group.children" :key="item.key" :index="item.path">
            <span>{{ item.title }}</span>
            <span v-if="item.status === 'planned'" class="admin-menu-badge">规划中</span>
          </el-menu-item>
        </el-sub-menu>
      </el-menu>
    </nav>

    <div class="admin-sidebar-footer">
      <template v-if="!collapsed">
        <div>Identity Hub · 管理面</div>
        <div>v1.0</div>
      </template>
      <template v-else>v1</template>
    </div>
  </aside>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { menuGroups } from '../../menu.js'

defineProps({
  collapsed: { type: Boolean, default: false }
})

defineEmits(['navigate'])

const route = useRoute()
const activePath = computed(() => route.path)
const groupKeys = menuGroups.map((group) => group.key)
</script>
