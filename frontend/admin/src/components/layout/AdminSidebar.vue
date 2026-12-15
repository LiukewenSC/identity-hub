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
        <el-sub-menu v-for="group in groups" :key="group.id" :index="String(group.id)">
          <template #title>
            <el-icon><component :is="iconFor(group)" /></el-icon>
            <span>{{ group.name }}</span>
          </template>
          <el-menu-item v-for="item in group.children" :key="item.id" :index="item.path">
            <span>{{ item.name }}</span>
            <span v-if="isPlanned(item)" class="admin-menu-badge">规划中</span>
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
import { Document, Grid, Key, Lock, Menu as MenuIcon, Setting, User } from '@element-plus/icons-vue'
import { parseMenuMeta, permissionState } from '../../permissions.js'

defineProps({
  collapsed: { type: Boolean, default: false }
})

defineEmits(['navigate'])

const route = useRoute()

// 种子 icon 名到图标组件的注册表；未登记的图标名回退默认图标，不因数据问题整树消失。
const ICONS = { User, Key, Lock, Grid, Document, Setting }

function iconFor(node) {
  return ICONS[node.icon] || MenuIcon
}

function isPlanned(node) {
  return parseMenuMeta(node).planned === true
}

// 侧栏只渲染目录下的页面项（BUTTON 仅供页内控制，不进导航）；空分组随之消失。
const groups = computed(() => (permissionState.menus || [])
  .filter((node) => node.type === 'DIRECTORY')
  .map((node) => ({
    ...node,
    children: (node.children || []).filter((item) => item.type === 'MENU' && !item.hidden && item.path)
  }))
  .filter((node) => node.children.length > 0))

const groupKeys = computed(() => groups.value.map((group) => String(group.id)))

// 子页面（如权限系统详情）不在菜单中，按最长匹配的菜单路径高亮所属分组项。
const activePath = computed(() => {
  const items = groups.value.flatMap((group) => group.children)
  const exact = items.find((item) => item.path === route.path)
  if (exact) return exact.path
  const parent = items
    .filter((item) => route.path.startsWith(`${item.path}/`))
    .sort((left, right) => right.path.length - left.path.length)[0]
  return parent?.path || route.path
})
</script>
