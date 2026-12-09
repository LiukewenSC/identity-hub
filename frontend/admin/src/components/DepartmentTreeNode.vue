<template>
  <li class="admin-tree-node">
    <div class="admin-tree-row">
      <button
        v-if="node.children && node.children.length"
        class="admin-tree-toggle"
        type="button"
        @click="expanded = !expanded"
      >
        {{ expanded ? '▾' : '▸' }}
      </button>
      <span v-else class="admin-tree-toggle-placeholder"></span>

      <div class="admin-tree-main">
        <strong>{{ node.name }}</strong>
        <code class="admin-tree-code">{{ node.deptCode }}</code>
        <span v-if="node.archived" class="admin-badge admin-badge-archived">归档</span>
        <span class="admin-sub">{{ node.userCount }} 人</span>
      </div>

      <div class="admin-tree-actions">
        <button class="admin-btn admin-btn-small" @click="$emit('create-child', node)">新建子部门</button>
        <button class="admin-btn admin-btn-small" @click="$emit('edit', node)">修改</button>
        <button
          v-if="String(node.id) !== '0' && !node.archived"
          class="admin-btn admin-btn-small admin-btn-danger"
          @click="$emit('archive', node)"
        >
          归档
        </button>
      </div>
    </div>

    <ul v-if="expanded && node.children && node.children.length" class="admin-tree-children">
      <DepartmentTreeNode
        v-for="child in node.children"
        :key="child.id"
        :node="child"
        @create-child="$emit('create-child', $event)"
        @edit="$emit('edit', $event)"
        @archive="$emit('archive', $event)"
      />
    </ul>
  </li>
</template>

<script setup>
import { ref } from 'vue'

defineOptions({ name: 'DepartmentTreeNode' })

defineProps({
  node: { type: Object, required: true }
})

defineEmits(['create-child', 'edit', 'archive'])

const expanded = ref(true)
</script>
