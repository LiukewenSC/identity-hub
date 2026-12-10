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
const groupKeys = menuGroups.map((group) => group.key)

// 子页面（如权限系统详情）不在菜单中，按最长匹配的菜单路径高亮所属分组项。
const activePath = computed(() => {
  const items = menuGroups.flatMap((group) => group.children)
  const exact = items.find((item) => item.path === route.path)
  if (exact) return exact.path
  const parent = items
    .filter((item) => route.path.startsWith(`${item.path}/`))
    .sort((left, right) => right.path.length - left.path.length)[0]
  return parent?.path || route.path
})
</script>
