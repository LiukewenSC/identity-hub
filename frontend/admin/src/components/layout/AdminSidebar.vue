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
        <template v-for="entry in entries" :key="entry.key">
          <el-sub-menu v-if="entry.kind === 'group'" :index="String(entry.node.id)">
            <template #title>
              <el-icon><component :is="iconFor(entry.node)" /></el-icon>
              <span>{{ entry.node.name }}</span>
            </template>
            <el-menu-item v-for="item in entry.children" :key="item.id" :index="item.path">
              <span>{{ item.name }}</span>
              <span v-if="isPlanned(item)" class="admin-menu-badge">规划中</span>
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="entry.node.path">
            <span>{{ entry.node.name }}</span>
            <span v-if="isPlanned(entry.node)" class="admin-menu-badge">规划中</span>
          </el-menu-item>
        </template>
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

// 按顶层祖先分组扁平化：嵌套目录的页面归入其顶层目录，无顶层目录的 MENU 自成条目，
// 与路由守卫的扁平可见口径保持一致（BUTTON 仅供页内控制，不进导航）；空分组随之消失。
const entries = computed(() => {
  const result = []
  const visit = (node, owner) => {
    let current = owner
    if (node.type === 'DIRECTORY') {
      if (!current) {
        current = { kind: 'group', key: `group-${node.id}`, node, children: [] }
        result.push(current)
      }
    } else if (node.type === 'MENU' && !node.hidden && node.path) {
      if (current) current.children.push(node)
      else result.push({ kind: 'item', key: `item-${node.id}`, node })
    }
    for (const child of node.children || []) visit(child, current)
  }
  for (const node of permissionState.menus || []) visit(node, null)
  return result.filter((entry) => entry.kind === 'item' || entry.children.length > 0)
})

const groupKeys = computed(() => entries.value
  .filter((entry) => entry.kind === 'group')
  .map((entry) => String(entry.node.id)))

// 子页面（如权限系统详情）不在菜单中，按最长匹配的菜单路径高亮所属分组项。
const activePath = computed(() => {
  const items = entries.value.flatMap((entry) => (entry.kind === 'group' ? entry.children : [entry.node]))
  const exact = items.find((item) => item.path === route.path)
  if (exact) return exact.path
  const parent = items
    .filter((item) => route.path.startsWith(`${item.path}/`))
    .sort((left, right) => right.path.length - left.path.length)[0]
  return parent?.path || route.path
})
</script>
