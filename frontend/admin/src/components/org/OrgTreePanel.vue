<template>
  <div class="org-panel-inner">
    <div class="org-panel-header">
      <h2 class="org-panel-title">
        组织机构
        <span class="org-panel-count">{{ nodeCount }}</span>
      </h2>
      <div class="org-panel-toolbar">
        <el-tooltip content="展开全部" placement="top" :show-after="450">
          <el-button text circle size="small" aria-label="展开全部" @click="expandAll">
            <el-icon><Expand /></el-icon>
          </el-button>
        </el-tooltip>
        <el-tooltip content="收起全部" placement="top" :show-after="450">
          <el-button text circle size="small" aria-label="收起全部" @click="collapseAll">
            <el-icon><Fold /></el-icon>
          </el-button>
        </el-tooltip>
        <el-tooltip content="刷新" placement="top" :show-after="450">
          <el-button text circle size="small" aria-label="刷新组织树" @click="$emit('refresh')">
            <el-icon><Refresh /></el-icon>
          </el-button>
        </el-tooltip>
        <el-tooltip content="新建根部门" placement="top" :show-after="450">
          <el-button v-if="hasOperation('department', 'create')" type="primary" circle size="small" aria-label="新建根部门" @click="$emit('create-root')">
            <el-icon><Plus /></el-icon>
          </el-button>
        </el-tooltip>
      </div>
    </div>

    <div class="org-panel-search">
      <el-input
        v-model="searchKeyword"
        size="small"
        clearable
        :prefix-icon="Search"
        placeholder="搜索部门名称或编码"
      />
    </div>

    <div class="org-tree-scroll">
      <div v-if="loading" class="org-tree-empty">组织树加载中...</div>
      <template v-else>
        <div
          class="org-tree-all"
          :class="{ 'is-selected': allSelected }"
          @click="$emit('select', null)"
        >
          <el-icon :size="15"><UserFilled /></el-icon>
          <span>全部人员</span>
          <span class="org-tree-all-count">{{ totalPeople }}</span>
        </div>

        <div v-if="error" class="admin-error">{{ error }}</div>
        <ul v-else-if="visibleTree.length" class="org-tree" role="tree" aria-label="组织机构">
          <OrgTreeNode
            v-for="node in visibleTree"
            :key="node.id"
            :node="node"
            :selected-id="selectedId"
            :expanded-keys="effectiveExpandedKeys"
            :keyword="searchKeyword.trim()"
            @select="$emit('select', $event)"
            @toggle="toggleNode"
            @create-child="$emit('create-child', $event)"
            @edit="$emit('edit', $event)"
            @move="$emit('move', $event)"
            @archive="$emit('archive', $event)"
          />
        </ul>
        <div v-else class="org-tree-empty">
          {{ searchKeyword.trim() ? '没有匹配的部门' : '暂无组织机构数据' }}
        </div>
      </template>
    </div>

    <div class="org-panel-footer">
      <el-checkbox
        :model-value="includeArchived"
        @change="$emit('toggle-archived', $event)"
      >
        包含归档部门
      </el-checkbox>
    </div>
  </div>
</template>

<script setup>
import { hasOperation } from '../../permissions.js'
import { computed, ref, watch } from 'vue'
import { Expand, Fold, Plus, Refresh, Search, UserFilled } from '@element-plus/icons-vue'
import OrgTreeNode from './OrgTreeNode.vue'

const props = defineProps({
  tree: { type: Array, default: () => [] },
  selectedId: { type: String, default: '' },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  includeArchived: { type: Boolean, default: false },
  totalPeople: { type: Number, default: 0 }
})

defineEmits([
  'select',
  'create-root',
  'create-child',
  'edit',
  'move',
  'archive',
  'toggle-archived',
  'refresh'
])

const searchKeyword = ref('')
const expandedKeys = ref([])

const allIds = computed(() => collectIds(props.tree))
const nodeCount = computed(() => allIds.value.length)
const allSelected = computed(() => !props.selectedId)

const filtered = computed(() => {
  const keyword = searchKeyword.value.trim()
  if (!keyword) {
    return { nodes: props.tree, ancestors: [] }
  }
  const ancestors = new Set()
  return { nodes: filterNodes(props.tree, keyword, ancestors), ancestors: Array.from(ancestors) }
})

const visibleTree = computed(() => filtered.value.nodes)
const effectiveExpandedKeys = computed(() => {
  const keys = new Set(expandedKeys.value)
  for (const id of filtered.value.ancestors) {
    keys.add(id)
  }
  return Array.from(keys)
})

watch(
  () => props.tree,
  (tree) => {
    const ids = collectIds(tree)
    if (!expandedKeys.value.length) {
      expandedKeys.value = ids
      return
    }
    expandedKeys.value = expandedKeys.value.filter((id) => ids.includes(id))
  },
  { immediate: true }
)

function collectIds(nodes) {
  const ids = []
  for (const node of nodes || []) {
    ids.push(String(node.id))
    ids.push(...collectIds(node.children || []))
  }
  return ids
}

function filterNodes(nodes, keyword, ancestors) {
  const lower = keyword.toLowerCase()
  const result = []
  for (const node of nodes || []) {
    const children = filterNodes(node.children || [], keyword, ancestors)
    const matched =
      String(node.name || '').toLowerCase().includes(lower) ||
      String(node.deptCode || '').toLowerCase().includes(lower)
    if (matched || children.length) {
      result.push({ ...node, children })
      if (children.length) {
        ancestors.add(String(node.id))
      }
    }
  }
  return result
}

function toggleNode(node) {
  const id = String(node.id)
  if (expandedKeys.value.includes(id)) {
    expandedKeys.value = expandedKeys.value.filter((key) => key !== id)
  } else {
    expandedKeys.value = [...expandedKeys.value, id]
  }
}

function expandAll() {
  expandedKeys.value = allIds.value
}

function collapseAll() {
  expandedKeys.value = []
}
</script>
