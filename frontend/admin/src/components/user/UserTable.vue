<template>
  <div>
    <el-table
      v-loading="loading"
      :data="users"
      row-key="id"
      class="admin-user-table"
      @row-click="(row) => $emit('row-click', row)"
    >
      <el-table-column label="工号" width="96">
        <template #default="{ row }">
          <code class="org-detail-code">{{ row.employeeNo }}</code>
        </template>
      </el-table-column>

      <el-table-column label="用户" min-width="150">
        <template #default="{ row }">
          <div class="org-user-main">
            <img
              v-if="row.avatarFileId"
              :src="userAvatarUrl(row)"
              alt="头像"
              class="user-table-avatar"
            />
            <div class="org-user-cell">
              <span class="org-user-name">{{ row.displayName || row.username }}</span>
              <span class="org-user-username">
                {{ row.username }}
                <template v-if="row.primaryDeptCode"> · {{ row.primaryDeptCode }}</template>
                <template v-if="row.partTimeDeptCount"> · 兼职 {{ row.partTimeDeptCount }}</template>
              </span>
            </div>
          </div>
        </template>
      </el-table-column>

      <el-table-column label="联系方式" min-width="160">
        <template #default="{ row }">
          <div>{{ row.email || '—' }}</div>
          <div class="org-user-contact">{{ row.phone || '—' }}</div>
        </template>
      </el-table-column>

      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <div class="org-status-cell">
            <StatusTag
              :enabled="row.enabled"
              :locked="row.locked"
              :archived="row.archived"
            />
            <el-tag v-if="isPartTimeMatch(row)" size="small" type="info" round>兼职</el-tag>
          </div>
        </template>
      </el-table-column>

      <el-table-column label="操作" width="124" fixed="right" align="right">
        <template #default="{ row }">
          <div class="admin-actions" @click.stop>
            <el-button v-if="hasOperation('user', 'update')" link type="primary" size="small" @click="$emit('edit', row)">
              编辑
            </el-button>
            <el-dropdown trigger="click" @command="(command) => handleCommand(command, row)">
              <el-button link size="small">
                更多
                <el-icon><ArrowDown /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="hasOperation('user', 'enable')" command="toggle-enabled">
                    {{ row.enabled ? '禁用账号' : '启用账号' }}
                  </el-dropdown-item>
                  <el-dropdown-item v-if="hasOperation('user', 'lock')" command="toggle-locked">
                    {{ row.locked ? '解锁账号' : '锁定账号' }}
                  </el-dropdown-item>
                  <el-dropdown-item v-if="hasOperation('user', 'reset-password')" command="reset-password">重置密码</el-dropdown-item>
                  <el-dropdown-item v-if="hasOperation('user', 'unlock')" command="unlock-auto-lock">解除自动锁定</el-dropdown-item>
                  <el-dropdown-item v-if="hasOperation('user', 'credential-enable')" command="toggle-credential">切换密码凭据</el-dropdown-item>
                  <el-dropdown-item v-if="hasOperation('user', 'archive')" command="toggle-archived" divided>
                    {{ row.archived ? '恢复用户' : '归档用户' }}
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </template>
      </el-table-column>

      <template #empty>
        <EmptyState :title="emptyTitle" :description="emptyDescription">
          <el-button v-if="!loading && hasOperation('user', 'create')" type="primary" @click="$emit('create-user')">
            新建用户
          </el-button>
        </EmptyState>
      </template>
    </el-table>

    <div class="org-content-pagination">
      <el-pagination
        :current-page="page"
        :page-size="size"
        :page-sizes="[20, 50, 100]"
        :total="total"
        background
        layout="total, sizes, prev, pager, next, jumper"
        @current-change="$emit('page-change', $event)"
        @size-change="$emit('size-change', $event)"
      />
    </div>
  </div>
</template>

<script setup>
import { hasOperation } from '../../permissions.js'
import { ArrowDown } from '@element-plus/icons-vue'
import { userAvatarUrl } from '../../api.js'
import EmptyState from '../common/EmptyState.vue'
import StatusTag from '../common/StatusTag.vue'

const props = defineProps({
  users: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  total: { type: Number, default: 0 },
  page: { type: Number, default: 1 },
  size: { type: Number, default: 20 },
  selectedDeptId: { type: String, default: '' },
  primaryDeptIds: { type: Array, default: () => [] },
  primaryOnly: { type: Boolean, default: false },
  emptyTitle: { type: String, default: '暂无人员' },
  emptyDescription: { type: String, default: '' }
})

const emit = defineEmits([
  'edit',
  'toggle-enabled',
  'toggle-locked',
  'toggle-archived',
  'reset-password',
  'unlock-auto-lock',
  'toggle-credential',
  'page-change',
  'size-change',
  'row-click',
  'create-user'
])

function isPartTimeMatch(row) {
  if (props.primaryOnly || !props.selectedDeptId || !row.primaryDeptId) {
    return false
  }
  return !props.primaryDeptIds.includes(String(row.primaryDeptId))
}

function handleCommand(command, row) {
  if (command === 'toggle-enabled') emit('toggle-enabled', row)
  else if (command === 'toggle-locked') emit('toggle-locked', row)
  else if (command === 'toggle-archived') emit('toggle-archived', row)
  else if (command === 'reset-password') emit('reset-password', row)
  else if (command === 'unlock-auto-lock') emit('unlock-auto-lock', row)
  else if (command === 'toggle-credential') emit('toggle-credential', row)
}
</script>

<style scoped>
.org-user-main {
  display: flex;
  align-items: center;
  gap: 10px;
}
.user-table-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  object-fit: cover;
  flex: none;
}
.org-status-cell {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.admin-user-table :deep(.el-table__row) {
  cursor: pointer;
}
</style>
