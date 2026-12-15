<template>
  <li
    class="org-tree-node"
    role="treeitem"
    :aria-expanded="hasChildren ? isExpanded : undefined"
    :aria-selected="isSelected"
  >
    <div
      class="org-tree-row"
      :class="{ 'is-selected': isSelected }"
      :title="nodeTitle"
      tabindex="0"
      @click="$emit('select', node)"
      @keydown.enter.prevent="$emit('select', node)"
      @keydown.space.prevent="$emit('select', node)"
      @keydown.right.prevent="hasChildren && !isExpanded && $emit('toggle', node)"
      @keydown.left.prevent="hasChildren && isExpanded && $emit('toggle', node)"
    >
      <button
        v-if="hasChildren"
        class="org-tree-toggle"
        type="button"
        :aria-label="isExpanded ? '收起子部门' : '展开子部门'"
        @click.stop="$emit('toggle', node)"
      >
        <el-icon :size="12">
          <ArrowDown v-if="isExpanded" />
          <ArrowRight v-else />
        </el-icon>
      </button>
      <span v-else class="org-tree-toggle-placeholder"></span>

      <span class="org-tree-icon">
        <el-icon :size="14">
          <FolderOpened v-if="hasChildren && isExpanded" />
          <Folder v-else-if="hasChildren" />
          <Document v-else />
        </el-icon>
      </span>

      <span class="org-tree-label">
        <HighlightText :text="node.name" :keyword="keyword" />
      </span>

      <span v-if="node.archived" class="org-tree-badge">归档</span>

      <span
        class="org-tree-count"
        :title="`直属主部门 ${node.primaryUserCount ?? 0} 人，含下级 ${node.subtreePrimaryUserCount ?? 0} 人`"
      >
        {{ node.primaryUserCount ?? 0 }}
      </span>

      <span v-if="!node.archived" class="org-tree-actions" @click.stop>
        <el-tooltip content="新建子部门" placement="top" :show-after="450">
          <button v-if="hasOperation('department', 'create')" class="org-tree-action" type="button" aria-label="新建子部门" @click="$emit('create-child', node)">
            <el-icon :size="13"><Plus /></el-icon>
          </button>
        </el-tooltip>

        <el-dropdown trigger="click" @command="handleCommand">
          <button class="org-tree-action" type="button" aria-label="更多部门操作">
            <el-icon :size="13"><MoreFilled /></el-icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-if="hasOperation('department', 'update')" command="edit">编辑部门</el-dropdown-item>
              <el-dropdown-item v-if="!isRoot && hasOperation('department', 'update')" command="move">移动部门</el-dropdown-item>
              <el-dropdown-item v-if="!isRoot && hasOperation('department', 'archive')" command="archive" divided>归档部门</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </span>
    </div>

    <ul v-if="hasChildren && isExpanded" class="org-tree-children" role="group">
      <OrgTreeNode
        v-for="child in node.children"
        :key="child.id"
        :node="child"
        :selected-id="selectedId"
        :expanded-keys="expandedKeys"
        :keyword="keyword"
        @select="$emit('select', $event)"
        @toggle="$emit('toggle', $event)"
        @create-child="$emit('create-child', $event)"
        @edit="$emit('edit', $event)"
        @move="$emit('move', $event)"
        @archive="$emit('archive', $event)"
      />
    </ul>
  </li>
</template>

<script setup>
import { hasOperation } from '../../permissions.js'
import { computed } from 'vue'
import {
  ArrowDown,
  ArrowRight,
  Document,
  Folder,
  FolderOpened,
  MoreFilled,
  Plus
} from '@element-plus/icons-vue'
import HighlightText from '../common/HighlightText.vue'

defineOptions({ name: 'OrgTreeNode' })

const props = defineProps({
  node: { type: Object, required: true },
  selectedId: { type: String, default: '' },
  expandedKeys: { type: Array, default: () => [] },
  keyword: { type: String, default: '' }
})

const emit = defineEmits(['select', 'toggle', 'create-child', 'edit', 'move', 'archive'])

const hasChildren = computed(() => Array.isArray(props.node.children) && props.node.children.length > 0)
const isExpanded = computed(() => props.expandedKeys.includes(String(props.node.id)))
const isSelected = computed(() => props.selectedId === String(props.node.id))
const isRoot = computed(() => String(props.node.id) === '0' || props.node.parentId === null)
const nodeTitle = computed(() =>
  props.node.deptCode ? `${props.node.name} · 编码 ${props.node.deptCode}` : props.node.name
)

function handleCommand(command) {
  emit(command, props.node)
}
</script>
