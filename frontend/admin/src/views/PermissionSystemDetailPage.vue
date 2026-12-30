<template>
  <div>
    <AdminPageHeader
      :title="system?.name || '权限系统'"
      :description="system ? `权限系统 code：${system.code}` : '加载权限系统信息…'"
    >
      <template #actions>
        <el-button @click="goBack">
          <el-icon><ArrowLeft /></el-icon>
          <span>返回权限系统</span>
        </el-button>
        <el-button :loading="loading" @click="refreshAll">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
        <el-button v-if="system && hasOperation('authz-permission-system', 'update')" @click="openSystemDialog">编辑权限系统</el-button>
      </template>
    </AdminPageHeader>

    <el-alert
      v-if="error"
      class="admin-page-alert"
      :title="error"
      type="error"
      :closable="false"
      show-icon
    />

    <div v-if="system" class="admin-card permission-overview">
      <div class="permission-overview-main">
        <div class="permission-overview-mark">{{ systemMark }}</div>
        <div class="permission-overview-copy">
          <div class="permission-overview-title">
            <h2>{{ system.name }}</h2>
            <el-tag v-if="system.builtin" type="primary" size="small" round>内置</el-tag>
            <el-tag :type="system.enabled ? 'success' : 'info'" size="small" round>
              {{ system.enabled ? '启用' : '禁用' }}
            </el-tag>
          </div>
          <div class="permission-overview-meta">
            code：<code class="org-detail-code">{{ system.code }}</code>
            · 更新于 {{ formatTime(system.updatedAt) }}
          </div>
          <p class="permission-overview-description">
            {{ system.description || '暂无描述' }}
          </p>
        </div>
      </div>

      <div class="permission-overview-stats">
        <div class="permission-stat">
          <strong>{{ roles.length }}</strong>
          <span>角色</span>
        </div>
        <div class="permission-stat">
          <strong>{{ functions.length }}</strong>
          <span>功能资源</span>
        </div>
        <div class="permission-stat">
          <strong>{{ flatMenus.length }}</strong>
          <span>菜单</span>
        </div>
      </div>
    </div>

    <div class="admin-card admin-table-card permission-tabs-card">
      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <el-tab-pane name="roles">
          <template #label>
            <span class="permission-tab-label">
              角色
              <span class="permission-tab-count">{{ roles.length }}</span>
            </span>
          </template>

          <div class="permission-tab-toolbar">
            <div class="permission-tab-actions">
              <el-button v-if="hasOperation('authz-role', 'create')" type="primary" @click="openRoleDialog()">
                <el-icon><Plus /></el-icon>
                <span>新建角色</span>
              </el-button>
              <el-button v-if="hasOperation('authz-role', 'assign-users')" @click="openUserRoleDialog">分配用户角色</el-button>
            </div>
            <el-button :loading="loading" @click="loadRoles">
              <el-icon><Refresh /></el-icon>
              <span>刷新</span>
            </el-button>
          </div>

          <el-table v-loading="loading" :data="roles" row-key="id">
            <el-table-column label="角色" min-width="280">
              <template #default="{ row }">
                <div class="admin-primary-cell">
                  <div class="permission-name-row">
                    <span class="admin-primary-text">{{ row.name }}</span>
                    <el-tag :type="row.enabled ? 'success' : 'info'" size="small" round>
                      {{ row.enabled ? '启用' : '禁用' }}
                    </el-tag>
                  </div>
                  <span class="admin-secondary-text">{{ row.code }}</span>
                  <span v-if="row.description" class="permission-cell-description">
                    {{ row.description }}
                  </span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="更新时间" width="180">
              <template #default="{ row }">
                <span class="admin-secondary-text">{{ formatTime(row.updatedAt) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="300" fixed="right" align="right">
              <template #default="{ row }">
                <div class="admin-actions">
                  <el-button v-if="hasOperation('authz-grant', 'replace-role-grants')" link type="primary" size="small" @click="openMenuGrantDialog(row)">菜单授权</el-button>
                  <el-button v-if="hasOperation('authz-role', 'update')" link type="primary" size="small" @click="openRoleDialog(row)">编辑</el-button>
                  <el-button v-if="hasOperation('authz-role', 'enable')" link size="small" @click="toggleRole(row)">
                    {{ row.enabled ? '禁用' : '启用' }}
                  </el-button>
                  <el-button v-if="hasOperation('authz-role', 'delete')" link type="danger" size="small" @click="removeRole(row)">删除</el-button>
                </div>
              </template>
            </el-table-column>
            <template #empty>
              <EmptyState title="还没有角色" description="在当前权限系统下创建第一个角色。">
                <el-button v-if="hasOperation('authz-role', 'create')" type="primary" @click="openRoleDialog()">新建角色</el-button>
              </EmptyState>
            </template>
          </el-table>
        </el-tab-pane>

        <el-tab-pane name="functions">
          <template #label>
            <span class="permission-tab-label">
              功能资源
              <span class="permission-tab-count">{{ functions.length }}</span>
            </span>
          </template>

          <div class="permission-tab-toolbar">
            <div class="permission-tab-actions">
              <el-button v-if="hasOperation('authz-function', 'create')" type="primary" @click="openFunctionDialog()">
                <el-icon><Plus /></el-icon>
                <span>新建功能资源</span>
              </el-button>
            </div>
            <el-button :loading="loading" @click="loadFunctions">
              <el-icon><Refresh /></el-icon>
              <span>刷新</span>
            </el-button>
          </div>

          <el-table v-loading="loading" :data="functions" row-key="id">
            <el-table-column label="功能资源" min-width="300">
              <template #default="{ row }">
                <div class="admin-primary-cell">
                  <div class="permission-name-row">
                    <span class="admin-primary-text">{{ row.name }}</span>
                    <el-tag :type="row.enabled ? 'success' : 'info'" size="small" round>
                      {{ row.enabled ? '启用' : '禁用' }}
                    </el-tag>
                  </div>
                  <span class="admin-secondary-text">{{ row.code }}</span>
                  <span v-if="row.description" class="permission-cell-description">
                    {{ row.description }}
                  </span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="操作目录" min-width="320">
              <template #default="{ row }">
                <div class="admin-inline-tags">
                  <el-tag
                    v-for="operation in row.operations"
                    :key="operation.code"
                    size="small"
                    effect="plain"
                    :title="operation.endpoint || ''"
                  >
                    {{ operation.code }}
                  </el-tag>
                  <span v-if="!row.operations?.length" class="admin-secondary-text">无操作</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="240" fixed="right" align="right">
              <template #default="{ row }">
                <div class="admin-actions">
                  <el-button v-if="hasOperation('authz-function', 'update')" link type="primary" size="small" @click="openFunctionDialog(row)">编辑</el-button>
                  <el-button v-if="hasOperation('authz-function', 'enable')" link size="small" @click="toggleFunction(row)">
                    {{ row.enabled ? '禁用' : '启用' }}
                  </el-button>
                  <el-button v-if="hasOperation('authz-function', 'delete')" link type="danger" size="small" @click="removeFunction(row)">软删</el-button>
                </div>
              </template>
            </el-table-column>
            <template #empty>
              <EmptyState title="还没有功能资源" description="创建功能资源，再为它配置操作目录。">
                <el-button v-if="hasOperation('authz-function', 'create')" type="primary" @click="openFunctionDialog()">新建功能资源</el-button>
              </EmptyState>
            </template>
          </el-table>
        </el-tab-pane>

        <el-tab-pane name="menus">
          <template #label>
            <span class="permission-tab-label">
              菜单
              <span class="permission-tab-count">{{ flatMenus.length }}</span>
            </span>
          </template>

          <div class="permission-tab-toolbar">
            <div class="permission-tab-actions">
              <el-button v-if="hasOperation('authz-menu', 'create')" type="primary" @click="openMenuDialog()">
                <el-icon><Plus /></el-icon>
                <span>新建根菜单</span>
              </el-button>
            </div>
            <el-button :loading="loading" @click="loadMenus">
              <el-icon><Refresh /></el-icon>
              <span>刷新</span>
            </el-button>
          </div>

          <el-table
            v-loading="loading"
            class="permission-menu-table"
            :data="menus"
            row-key="id"
            default-expand-all
            :indent="28"
            :row-class-name="({ row }) => `permission-menu-depth-${row._depth || 0}`"
            :tree-props="{ children: 'children' }"
          >
            <el-table-column label="菜单" min-width="340">
              <template #default="{ row }">
                <div class="permission-menu-cell">
                  <div class="permission-name-row">
                    <span class="admin-primary-text" :class="`permission-menu-name--${String(row.type || '').toLowerCase()}`">{{ row.name }}</span>
                    <el-tag
                      size="small"
                      effect="plain"
                      :type="row.type === 'DIRECTORY' ? 'primary' : row.type === 'MENU' ? 'success' : 'info'"
                    >{{ row.type }}</el-tag>
                  </div>
                  <span class="admin-secondary-text">{{ row.code }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="路径" min-width="220">
              <template #default="{ row }">
                <code v-if="row.path" class="org-detail-code">{{ row.path }}</code>
                <span v-else class="admin-secondary-text">—</span>
              </template>
            </el-table-column>
            <el-table-column label="关联功能资源" min-width="240">
              <template #default="{ row }">
                <span v-if="row.functionId">
                  {{ functionNameById(row.functionId) }}
                  <code class="org-detail-code">{{ row.operationCode || '*' }}</code>
                </span>
                <span v-else class="admin-secondary-text">—</span>
              </template>
            </el-table-column>
            <el-table-column label="隐藏" width="50">
              <template #default="{ row }">
                <el-tag v-if="row.hidden" size="small" type="info">是</el-tag>
                <span v-else class="admin-secondary-text">否</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="240" fixed="right" align="right">
              <template #default="{ row }">
                <div class="admin-actions">
                  <el-button v-if="hasOperation('authz-menu', 'update')" link type="primary" size="small" @click="openMenuDialog(row)">编辑</el-button>
                  <el-button v-if="hasOperation('authz-menu', 'create')" link size="small" @click="openMenuDialog(null, row.id)">新增子级</el-button>
                  <el-button v-if="hasOperation('authz-menu', 'delete')" link type="danger" size="small" @click="removeMenu(row)">删除</el-button>
                </div>
              </template>
            </el-table-column>
            <template #empty>
              <EmptyState title="还没有菜单" description="创建目录、菜单或按钮，并关联功能资源操作。">
                <el-button v-if="hasOperation('authz-menu', 'create')" type="primary" @click="openMenuDialog()">新建根菜单</el-button>
              </EmptyState>
            </template>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="授权" name="grants">
          <div class="permission-tab-toolbar">
            <div class="permission-tab-actions">
              <span class="permission-toolbar-label">主体类型</span>
              <el-select
                v-model="grantSubjectFilter"
                class="permission-subject-filter"
                placeholder="全部主体"
              >
                <el-option label="全部主体" value="" />
                <el-option label="角色" value="ROLE" />
                <el-option label="用户" value="USER" />
                <el-option label="机构" value="DEPT" />
                <el-option label="上级机构" value="RELATIONDEPT" />
                <el-option label="机构 + 角色" value="DEPT_ROLE" />
              </el-select>
              <el-input
                v-model="grantKeyword"
                class="permission-grant-search"
                clearable
                placeholder="搜索主体 / 功能 / 描述"
              />
              <el-button v-if="hasOperation('authz-grant', 'create')" type="primary" :disabled="!functions.length" @click="openGrantDialog">
                <el-icon><Plus /></el-icon>
                <span>新增授权</span>
              </el-button>
            </div>
            <el-button :loading="loading" @click="loadGrants">
              <el-icon><Refresh /></el-icon>
              <span>刷新</span>
            </el-button>
          </div>

          <el-table v-loading="loading" :data="filteredGrants" row-key="id">
            <el-table-column label="功能资源" min-width="240">
              <template #default="{ row }">
                <div class="admin-primary-cell">
                  <span class="admin-primary-text">{{ functionName(row.functionCode) }}</span>
                  <span class="admin-secondary-text">{{ row.functionCode }}</span>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140">
              <template #default="{ row }">
                <code class="org-detail-code">{{ row.operationCode }}</code>
              </template>
            </el-table-column>
            <el-table-column label="主体" min-width="340">
              <template #default="{ row }">
                <div class="admin-inline-tags">
                  <el-tag size="small" effect="plain">{{ subjectTypeLabel(row.subject) }}</el-tag>
                  <code class="org-detail-code">{{ row.subject }}</code>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="描述" min-width="240">
              <template #default="{ row }">
                <span v-if="row.description">{{ row.description }}</span>
                <span v-else class="admin-secondary-text">—</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="100" fixed="right" align="right">
              <template #default="{ row }">
                <el-button v-if="hasOperation('authz-grant', 'delete')" link type="danger" size="small" @click="removeGrant(row)">删除</el-button>
              </template>
            </el-table-column>
            <template #empty>
              <EmptyState title="还没有授权" description="为角色、用户、机构或上级机构新增功能资源授权。" />
            </template>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="预览" name="preview">
          <div class="permission-tab-toolbar">
            <div class="permission-tab-actions">
              <span class="permission-toolbar-label">用户</span>
              <el-select
                v-model="previewUserId"
                class="permission-user-select"
                placeholder="选择用户"
                filterable
                @change="onPreviewUserChange"
              >
                <el-option
                  v-for="user in users"
                  :key="user.id"
                  :label="`${user.displayName} (${user.employeeNo})`"
                  :value="String(user.id)"
                />
              </el-select>
              <el-button
                type="primary"
                v-if="hasOperation('authz-grant', 'preview')" :disabled="!previewUserId"
                :loading="previewLoading"
                @click="loadPreview"
              >
                预览
              </el-button>
            </div>
          </div>

          <div v-if="previewData" class="permission-preview">
            <el-descriptions :column="2" border>
              <el-descriptions-item label="用户">{{ previewData.employeeNo || '—' }}</el-descriptions-item>
              <el-descriptions-item label="主体数量">{{ previewData.subjects?.length || 0 }}</el-descriptions-item>
            </el-descriptions>

            <div class="permission-preview-section">
              <h3 class="permission-preview-title">用户主体</h3>
              <div class="admin-inline-tags">
                <el-tag v-for="subject in previewData.subjects" :key="subject" size="small" effect="plain">
                  {{ subject }}
                </el-tag>
                <span v-if="!previewData.subjects?.length" class="admin-secondary-text">无主体</span>
              </div>
            </div>

            <div class="permission-preview-section">
              <h3 class="permission-preview-title">允许的操作</h3>
              <el-table :data="previewData.operations" size="small">
                <el-table-column prop="functionCode" label="功能资源 code" />
                <el-table-column prop="operationCode" label="操作码" />
              </el-table>
            </div>

            <div class="permission-preview-section">
              <h3 class="permission-preview-title">可见菜单</h3>
              <el-tree
                :data="previewData.menus"
                node-key="id"
                :props="{ label: 'name', children: 'children' }"
                default-expand-all
              />
            </div>
          </div>
          <EmptyState v-else title="选择一个用户" description="选择用户后预览其主体、允许的操作和可见菜单。" />
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="systemDialogVisible" title="编辑权限系统" width="520px">
      <el-alert v-if="systemFormError" :title="systemFormError" type="error" :closable="false" show-icon />
      <el-form class="permission-form" label-width="90px">
        <el-form-item label="code">
          <el-input v-model="systemForm.code" disabled maxlength="64" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="systemForm.name" maxlength="128" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="systemForm.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="systemDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveSystem">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="roleDialogVisible"
      :title="roleMode === 'create' ? '新建角色' : '修改角色'"
      width="620px"
      destroy-on-close
    >
      <el-alert v-if="roleFormError" :title="roleFormError" type="error" :closable="false" show-icon />
      <el-form class="permission-form" label-width="90px">
        <el-form-item label="code">
          <el-input v-model="roleForm.code" :disabled="roleMode === 'edit'" maxlength="64" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="roleForm.name" maxlength="128" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="roleForm.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
        <section class="admin-section">
          <h3>扩展信息</h3>
          <DictionaryFields
            v-if="roleDialogVisible"
            :key="roleDictKey"
            :model-value="roleForm.dicts"
            type="ROLE"
            @update:model-value="roleForm.dicts = $event"
            @status-change="roleDictStatus = $event"
            @validity-change="roleDictValid = $event"
          />
        </section>
      </el-form>
      <template #footer>
        <el-button @click="roleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveRole">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="userRoleDialogVisible" title="分配用户角色" width="560px">
      <el-alert v-if="userRoleError" :title="userRoleError" type="error" :closable="false" show-icon />
      <el-form class="permission-form" label-width="90px">
        <el-form-item label="用户">
          <el-select v-model="userRoleUserId" filterable placeholder="选择用户" @change="onUserRoleUserChange">
            <el-option
              v-for="user in users"
              :key="user.id"
              :label="`${user.displayName} (${user.employeeNo})`"
              :value="String(user.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="角色">
          <el-checkbox-group v-model="userRoleIds" :disabled="!userRoleUserId">
            <el-checkbox v-for="role in roles" :key="role.id" :value="String(role.id)">
              {{ role.name }}
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="userRoleDialogVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!userRoleUserId" :loading="saving" @click="saveUserRoles">
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="menuGrantDialogVisible" :title="`菜单授权 - ${menuGrantRole?.name || ''}`" width="720px">
      <el-alert v-if="menuGrantError" :title="menuGrantError" type="error" :closable="false" show-icon />
      <el-alert
        v-if="menuGrantReadonly"
        title="系统管理员的种子授权为全部功能通配，只读展示，不可在此修改。"
        type="info"
        :closable="false"
        show-icon
      />
      <el-tree
        ref="menuGrantTreeRef"
        :data="menus"
        node-key="id"
        :props="{ label: 'name', children: 'children' }"
        show-checkbox
        default-expand-all
        :disabled="menuGrantReadonly"
      />
      <template #footer>
        <el-button @click="menuGrantDialogVisible = false">取消</el-button>
        <el-button v-if="!menuGrantReadonly" type="primary" :loading="savingMenuGrants" @click="saveMenuGrants">
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="functionDialogVisible"
      :title="functionMode === 'create' ? '新建功能资源' : '修改功能资源'"
      width="800px"
    >
      <el-alert v-if="functionFormError" :title="functionFormError" type="error" :closable="false" show-icon />
      <el-form class="permission-form" label-width="90px">
        <el-form-item label="code">
          <el-input v-model="functionForm.code" :disabled="functionMode === 'edit'" maxlength="64" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="functionForm.name" maxlength="128" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="functionForm.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>

      <div class="permission-subheader">
        <span>操作目录</span>
        <el-button size="small" @click="addOperationRow">
          <el-icon><Plus /></el-icon>
          <span>添加操作</span>
        </el-button>
      </div>
      <el-table :data="functionForm.operations" size="small">
        <el-table-column label="操作码" width="180">
          <template #default="{ row }">
            <el-input v-model="row.code" maxlength="64" placeholder="read" />
          </template>
        </el-table-column>
        <el-table-column label="名称" min-width="160">
          <template #default="{ row }">
            <el-input v-model="row.name" maxlength="128" placeholder="查看" />
          </template>
        </el-table-column>
        <el-table-column label="endpoint（可选）" min-width="260">
          <template #default="{ row }">
            <el-input v-model="row.endpoint" maxlength="512" placeholder="GET /api/..." />
          </template>
        </el-table-column>
        <el-table-column label="" width="70" align="right">
          <template #default="{ $index }">
            <el-button link type="danger" size="small" @click="functionForm.operations.splice($index, 1)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="functionDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveFunction">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="grantDialogVisible" title="新增授权" width="640px">
      <el-alert v-if="grantFormError" :title="grantFormError" type="error" :closable="false" show-icon />
      <el-form class="permission-form" label-width="90px">
        <el-form-item label="功能资源">
          <el-select
            v-model="grantForm.functionId"
            filterable
            placeholder="选择功能资源"
            @change="onGrantFunctionChange"
          >
            <el-option v-for="fn in functions" :key="fn.id" :label="fn.name" :value="String(fn.id)" />
          </el-select>
        </el-form-item>
        <el-form-item label="操作码">
          <el-select v-model="grantForm.operationCode" placeholder="选择操作">
            <el-option label="全部操作（*）" value="*" />
            <el-option
              v-for="operation in grantOperations"
              :key="operation.code"
              :label="`${operation.name}（${operation.code}）`"
              :value="operation.code"
            />
          </el-select>
        </el-form-item>
        <SubjectSelector
          v-model="grantSubjectSelection"
          :roles="roles"
          :users="users"
          :departments="departments"
          :system-code="system?.code || ''"
        />
        <el-form-item label="描述">
          <el-input v-model="grantForm.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="grantDialogVisible = false">取消</el-button>
        <el-button type="primary" :disabled="!grantForm.functionId || !grantSubject" :loading="saving" @click="saveGrant">
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="menuDialogVisible" :title="menuMode === 'create' ? '新建菜单' : '修改菜单'" width="720px">
      <el-alert v-if="menuFormError" :title="menuFormError" type="error" :closable="false" show-icon />
      <el-form class="permission-form" label-width="110px">
        <el-form-item label="父菜单">
          <el-select v-model="menuForm.parentId" filterable>
            <el-option label="根节点" value="0" />
            <el-option
              v-for="menu in menuParentOptions"
              :key="menu.id"
              :label="`${'— '.repeat(menu.depth)}${menu.name}`"
              :value="String(menu.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="code">
          <el-input v-model="menuForm.code" :disabled="menuMode === 'edit'" maxlength="64" />
        </el-form-item>
        <el-form-item label="名称">
          <el-input v-model="menuForm.name" maxlength="128" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="menuForm.type">
            <el-option label="目录" value="DIRECTORY" />
            <el-option label="菜单" value="MENU" />
            <el-option label="按钮" value="BUTTON" />
            <el-option label="外链" value="EXTERNAL" />
          </el-select>
        </el-form-item>
        <el-form-item label="路径">
          <el-input v-model="menuForm.path" maxlength="512" />
        </el-form-item>
        <el-form-item label="组件">
          <el-input v-model="menuForm.component" maxlength="128" />
        </el-form-item>
        <el-form-item label="图标">
          <el-input v-model="menuForm.icon" maxlength="512" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="menuForm.sortOrder" :min="0" />
        </el-form-item>
        <el-form-item label="隐藏">
          <el-switch v-model="menuForm.hidden" />
        </el-form-item>
        <el-form-item label="关联功能资源">
          <el-select
            v-model="menuForm.functionId"
            clearable
            filterable
            placeholder="不关联"
            @change="onMenuFunctionChange"
          >
            <el-option v-for="fn in functions" :key="fn.id" :label="fn.name" :value="String(fn.id)" />
          </el-select>
        </el-form-item>
        <el-form-item label="操作码">
          <el-select v-model="menuForm.operationCode" clearable placeholder="不限制">
            <el-option label="任意操作（*）" value="*" />
            <el-option
              v-for="operation in menuOperations"
              :key="operation.code"
              :label="`${operation.name}（${operation.code}）`"
              :value="operation.code"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="menuForm.description" type="textarea" :rows="2" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="menuDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveMenu">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { hasOperation } from '../permissions.js'
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, Plus, Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import EmptyState from '../components/common/EmptyState.vue'
import SubjectSelector from '../components/SubjectSelector.vue'
import DictionaryFields from '../components/dictionary/DictionaryFields.vue'
import { buildSubjectExpression, subjectTypeLabelOf, subjectTypeOf } from '../components/subjectExpression.js'
import {
  addGrant,
  createFunction,
  createMenu,
  createRole,
  deleteFunction,
  deleteGrant,
  deleteMenu,
  deleteRole,
  errorMessage,
  getPermissionSystem,
  getRole,
  listFunctions,
  listGrants,
  listMenuTree,
  listPermissionDepartmentOptions,
  listPermissionUserOptions,
  listRoles,
  listUserRoles,
  previewByUserId,
  replaceRoleGrants,
  replaceUserRoles,
  setFunctionEnabled,
  setRoleEnabled,
  updateFunction,
  updateMenu,
  updatePermissionSystem,
  updateRole
} from '../api.js'

const route = useRoute()
const router = useRouter()

const systemId = computed(() => String(route.params.systemId || ''))
const system = ref(null)
const activeTab = ref('roles')
const loading = ref(false)
const saving = ref(false)
const error = ref('')

const roles = ref([])
const functions = ref([])
const menus = ref([])
const users = ref([])
const departments = ref([])
const grants = ref([])
const grantSubjectFilter = ref('')
const grantKeyword = ref('')

const previewUserId = ref('')
const previewData = ref(null)
const previewLoading = ref(false)

const systemDialogVisible = ref(false)
const systemForm = ref({ code: '', name: '', description: '' })
const systemFormError = ref('')

const roleDialogVisible = ref(false)
const roleMode = ref('create')
const roleForm = ref({ id: '', code: '', name: '', description: '', dicts: {} })
const roleFormError = ref('')
const roleDictStatus = ref('loading')
const roleDictValid = ref(true)
const roleDictKey = ref(0)

const userRoleDialogVisible = ref(false)
const userRoleUserId = ref('')
const userRoleIds = ref([])
const userRoleError = ref('')

const menuGrantDialogVisible = ref(false)
const menuGrantRole = ref(null)
const menuGrantReadonly = ref(false)
const menuGrantTreeRef = ref(null)
const menuGrantSnapshot = ref([])
const menuGrantError = ref('')
const savingMenuGrants = ref(false)

const functionDialogVisible = ref(false)
const functionMode = ref('create')
const functionForm = ref({ id: '', code: '', name: '', description: '', operations: [] })
const functionFormError = ref('')

const grantDialogVisible = ref(false)
const grantForm = ref({
  functionId: '',
  operationCode: '*',
  subjectType: 'ROLE',
  roleId: '',
  userId: '',
  deptId: '',
  description: ''
})
const grantFormError = ref('')
const grantFunction = computed(() => functions.value.find((fn) => String(fn.id) === grantForm.value.functionId) || null)
const grantOperations = computed(() => grantFunction.value?.operations || [])
// 共享选择器的双向桥：grantForm 字段不变，表达式由共享建构器按类型打头语法生成。
const grantSubjectSelection = computed({
  get: () => ({
    subjectType: grantForm.value.subjectType,
    userId: grantForm.value.userId,
    deptId: grantForm.value.deptId,
    roleId: grantForm.value.roleId
  }),
  set: (value) => {
    grantForm.value = { ...grantForm.value, ...value }
  }
})
const grantSubject = computed(() => {
  if (!system.value) return ''
  return buildSubjectExpression(grantSubjectSelection.value, {
    roles: roles.value,
    users: users.value,
    departments: departments.value,
    systemCode: system.value.code
  })
})

const filteredGrants = computed(() => {
  const keyword = grantKeyword.value.trim().toLowerCase()
  return grants.value.filter((grant) => {
    const type = subjectTypeOf(grant.subject)
    if (grantSubjectFilter.value && type !== grantSubjectFilter.value) return false
    if (!keyword) return true
    return [grant.subject, grant.functionCode, functionName(grant.functionCode), grant.description]
      .filter(Boolean)
      .some((value) => String(value).toLowerCase().includes(keyword))
  })
})

const menuDialogVisible = ref(false)
const menuMode = ref('create')
const editingMenuId = ref('')
const menuForm = ref({
  parentId: '0',
  code: '',
  name: '',
  type: 'MENU',
  path: '',
  component: '',
  icon: '',
  sortOrder: 0,
  hidden: false,
  functionId: '',
  operationCode: '',
  description: ''
})
const menuFormError = ref('')
const menuFunction = computed(() => functions.value.find((fn) => String(fn.id) === menuForm.value.functionId) || null)
const menuOperations = computed(() => menuFunction.value?.operations || [])

const systemMark = computed(() => (system.value?.code || 'PS').slice(0, 2).toUpperCase())

const flatMenus = computed(() => {
  const result = []
  const walk = (nodes, depth) => {
    for (const node of nodes || []) {
      result.push({ ...node, depth })
      walk(node.children, depth + 1)
    }
  }
  walk(menus.value, 0)
  return result
})
const menuParentOptions = computed(() => {
  if (menuMode.value !== 'edit' || !editingMenuId.value) return flatMenus.value
  const blocked = new Set()
  const find = (nodes) => {
    for (const node of nodes || []) {
      if (String(node.id) === editingMenuId.value) {
        collectMenuIds(node, blocked)
        return true
      }
      if (find(node.children)) return true
    }
    return false
  }
  find(menus.value)
  return flatMenus.value.filter((menu) => !blocked.has(String(menu.id)))
})

watch(systemId, init, { immediate: true })

async function init() {
  if (!systemId.value) {
    router.replace({ name: 'authorization-permission-systems' })
    return
  }
  const allowedTabs = ['roles', 'functions', 'menus', 'grants', 'preview']
  activeTab.value = allowedTabs.includes(String(route.query.tab)) ? String(route.query.tab) : 'roles'
  previewUserId.value = route.query.userId ? String(route.query.userId) : ''
  await refreshAll()
}

async function refreshAll() {
  if (!systemId.value) return
  loading.value = true
  error.value = ''
  try {
    const [
      systemResponse,
      roleResponse,
      functionResponse,
      menuResponse,
      userResponse,
      departmentResponse
    ] = await Promise.all([
      getPermissionSystem(systemId.value),
      listRoles(systemId.value),
      listFunctions(systemId.value, false),
      listMenuTree(systemId.value, false),
      listPermissionUserOptions(systemId.value, { limit: 200 }),
      listPermissionDepartmentOptions(systemId.value)
    ])
    system.value = systemResponse.data.data
    roles.value = roleResponse.data.data || []
    functions.value = functionResponse.data.data || []
    menus.value = menuResponse.data.data || []
    annotateMenuDepth(menus.value)
    users.value = userResponse.data.data || []
    departments.value = departmentResponse.data.data || []
    if (!users.value.some((user) => String(user.id) === previewUserId.value)) {
      previewUserId.value = users.value.length ? String(users.value[0].id) : ''
    }
    if (activeTab.value === 'grants') await loadGrants()
    if (activeTab.value === 'preview' && previewUserId.value) await loadPreview()
    syncQuery()
  } catch (requestError) {
    if (!isAuthError(requestError)) error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
}

function goBack() {
  router.push({ name: 'authorization-permission-systems' })
}

function onTabChange() {
  if (activeTab.value === 'grants') loadGrants()
  if (activeTab.value === 'preview' && previewUserId.value) loadPreview()
  syncQuery()
}

function syncQuery() {
  const query = {}
  if (activeTab.value !== 'roles') query.tab = activeTab.value
  if (activeTab.value === 'preview' && previewUserId.value) query.userId = previewUserId.value
  router.replace({ query })
}

function isAuthError(requestError) {
  const status = requestError?.response?.status
  return status === 401 || status === 503
}

function formatTime(value) {
  if (!value) return '—'
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

function functionName(code) {
  return functions.value.find((fn) => fn.code === code)?.name || code
}

function subjectTypeLabel(subject) {
  return subjectTypeLabelOf(subject)
}

function functionNameById(id) {
  return functions.value.find((fn) => String(fn.id) === String(id))?.name || id
}

async function loadRoles() {
  if (!systemId.value) return
  loading.value = true
  try {
    const response = await listRoles(systemId.value)
    roles.value = response.data.data || []
    syncQuery()
  } catch (requestError) {
    if (!isAuthError(requestError)) error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
}

async function loadFunctions() {
  if (!systemId.value) return
  loading.value = true
  try {
    const response = await listFunctions(systemId.value, false)
    functions.value = response.data.data || []
  } catch (requestError) {
    if (!isAuthError(requestError)) error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
}

// 菜单树行类需要深度来逐级画竖线，加载时把深度写回节点本身。
function annotateMenuDepth(nodes, depth = 0) {
  for (const node of nodes || []) {
    node._depth = depth
    annotateMenuDepth(node.children, depth + 1)
  }
}

async function loadMenus() {
  if (!systemId.value) return
  loading.value = true
  try {
    const response = await listMenuTree(systemId.value, false)
    menus.value = response.data.data || []
    annotateMenuDepth(menus.value)
  } catch (requestError) {
    if (!isAuthError(requestError)) error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
}

async function loadGrants() {
  if (!systemId.value) {
    grants.value = []
    return
  }
  loading.value = true
  try {
    const response = await listGrants(systemId.value)
    grants.value = response.data.data || []
  } catch (requestError) {
    if (!isAuthError(requestError)) error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
}

async function loadPreview() {
  if (!systemId.value || !previewUserId.value) return
  previewLoading.value = true
  try {
    const response = await previewByUserId(systemId.value, previewUserId.value)
    previewData.value = response.data.data
  } catch (requestError) {
    if (!isAuthError(requestError)) error.value = errorMessage(requestError)
  } finally {
    previewLoading.value = false
  }
}

async function onPreviewUserChange() {
  syncQuery()
  await loadPreview()
}

function openSystemDialog() {
  systemForm.value = {
    code: system.value?.code || '',
    name: system.value?.name || '',
    description: system.value?.description || ''
  }
  systemFormError.value = ''
  systemDialogVisible.value = true
}

async function saveSystem() {
  systemFormError.value = ''
  saving.value = true
  try {
    const response = await updatePermissionSystem(systemId.value, {
      name: systemForm.value.name,
      description: systemForm.value.description
    })
    system.value = response.data.data
    systemDialogVisible.value = false
    ElMessage.success('权限系统已保存')
  } catch (requestError) {
    if (!isAuthError(requestError)) systemFormError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function openRoleDialog(role = null) {
  if (role) {
    try {
      const response = await getRole(systemId.value, role.id)
      const detail = response.data?.data || {}
      roleMode.value = 'edit'
      roleForm.value = {
        id: role ? String(role.id) : '',
        code: detail.code || '',
        name: detail.name || '',
        description: detail.description || '',
        dicts: { ...(detail.dicts || {}) }
      }
    } catch (requestError) {
      if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
      return
    }
  } else {
    roleMode.value = 'create'
    roleForm.value = {
      id: '',
      code: '',
      name: '',
      description: '',
      dicts: {}
    }
  }
  roleFormError.value = ''
  roleDictStatus.value = 'loading'
  roleDictValid.value = true
  roleDictKey.value += 1
  roleDialogVisible.value = true
}

async function saveRole() {
  roleFormError.value = ''
  if (roleDictStatus.value === 'ready' && !roleDictValid.value) {
    ElMessage.error('请修正扩展字段内容')
    return
  }
  saving.value = true
  try {
    const dicts = roleDictStatus.value === 'ready' && Object.keys(roleForm.value.dicts || {}).length > 0
      ? roleForm.value.dicts
      : undefined
    if (roleMode.value === 'create') {
      const payload = {
        code: roleForm.value.code,
        name: roleForm.value.name,
        description: roleForm.value.description
      }
      if (dicts) payload.dicts = dicts
      await createRole(systemId.value, payload)
    } else {
      const payload = {
        name: roleForm.value.name,
        description: roleForm.value.description
      }
      if (dicts) payload.dicts = dicts
      await updateRole(systemId.value, roleForm.value.id, payload)
    }
    roleDialogVisible.value = false
    await loadRoles()
    ElMessage.success('角色已保存')
  } catch (requestError) {
    if (!isAuthError(requestError)) roleFormError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function toggleRole(role) {
  try {
    await setRoleEnabled(systemId.value, role.id, !role.enabled)
    await loadRoles()
  } catch (requestError) {
    if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
  }
}

async function removeRole(role) {
  try {
    await ElMessageBox.confirm(`删除角色“${role.name}”？仍被授权引用时会被拒绝。`, '删除角色', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await deleteRole(systemId.value, role.id)
    await loadRoles()
    ElMessage.success('角色已删除')
  } catch (requestError) {
    if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
  }
}

function openUserRoleDialog() {
  userRoleUserId.value = ''
  userRoleIds.value = []
  userRoleError.value = ''
  userRoleDialogVisible.value = true
}

async function onUserRoleUserChange() {
  userRoleIds.value = []
  if (!userRoleUserId.value) return
  try {
    const response = await listUserRoles(systemId.value, userRoleUserId.value)
    userRoleIds.value = (response.data.data || []).map((role) => String(role.id))
  } catch (requestError) {
    if (!isAuthError(requestError)) userRoleError.value = errorMessage(requestError)
  }
}

async function saveUserRoles() {
  userRoleError.value = ''
  saving.value = true
  try {
    await replaceUserRoles(systemId.value, userRoleUserId.value, userRoleIds.value)
    userRoleDialogVisible.value = false
    ElMessage.success('用户角色已保存')
  } catch (requestError) {
    if (!isAuthError(requestError)) userRoleError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

function menuNodesById() {
  const map = new Map()
  const walk = (nodes) => {
    for (const node of nodes || []) {
      map.set(String(node.id), node)
      walk(node.children)
    }
  }
  walk(menus.value)
  return map
}

// 由角色既有授权反推树勾选：节点绑定的功能操作被授权（或该功能为通配授权）时勾选该节点。
function checkedIdsForGrants(roleGrants) {
  const walk = (nodes) => {
    const ids = []
    for (const node of nodes || []) {
      if (node.functionId) {
        const fid = String(node.functionId)
        const on = roleGrants.some((g) => String(g.functionId) === fid
          && (g.operationCode === '*' || !node.operationCode || node.operationCode === '*'
            || g.operationCode === node.operationCode))
        if (on) ids.push(String(node.id))
      }
      ids.push(...walk(node.children))
    }
    return ids
  }
  return walk(menus.value)
}

async function openMenuGrantDialog(role) {
  menuGrantRole.value = role
  menuGrantReadonly.value = Boolean(system.value?.builtin && role.code === 'platform-admin')
  menuGrantError.value = ''
  menuGrantSnapshot.value = []
  menuGrantDialogVisible.value = true
  try {
    const response = await listGrants(systemId.value, { roleId: role.id })
    const roleGrants = response.data?.data || []
    menuGrantSnapshot.value = roleGrants
    await nextTick()
    menuGrantTreeRef.value?.setCheckedKeys(checkedIdsForGrants(roleGrants), false)
  } catch (requestError) {
    if (!isAuthError(requestError)) menuGrantError.value = errorMessage(requestError)
  }
}

function catalogOps(fn) {
  return (fn?.operations || []).map((op) => op.code).filter(Boolean)
}

function nodeOps(node) {
  if (!node.operationCode || node.operationCode === '*') {
    return catalogOps(functions.value.find((fn) => String(fn.id) === String(node.functionId)))
  }
  return [node.operationCode]
}

async function saveMenuGrants() {
  if (!menuGrantRole.value) return
  savingMenuGrants.value = true
  menuGrantError.value = ''
  try {
    const byId = menuNodesById()
    const opMap = new Map()
    const addOp = (fid, op) => {
      opMap.set(`${fid}.${op}`, { functionId: String(fid), operationCode: op })
    }
    // 半选父节点的自身绑定（典型为菜单 read）同样计入：仅全选会让"取消一个按钮"连带丢掉 read。
    const checkedIds = [
      ...(menuGrantTreeRef.value?.getCheckedKeys(false) || []),
      ...(menuGrantTreeRef.value?.getHalfCheckedKeys?.() || [])
    ]
    const represented = new Set()
    for (const node of byId.values()) {
      if (!node.functionId) continue
      for (const op of nodeOps(node)) represented.add(`${node.functionId}.${op}`)
    }
    for (const id of checkedIds) {
      const node = byId.get(String(id))
      if (!node?.functionId) continue
      for (const op of nodeOps(node)) addOp(node.functionId, op)
    }
    // 菜单树表示不了的操作（如无节点承载的 read）不在树保存的管辖内：后端是整表替换，
    // 若不保留快照中的未表示项，一次树保存会静默删除它们，只能去原始授权列表重新维护。
    for (const grant of menuGrantSnapshot.value) {
      const fn = functions.value.find((item) => String(item.id) === String(grant.functionId))
      if (!fn || fn.enabled === false) continue
      if (grant.operationCode === '*') {
        // 通配须先展开再只保留未表示部分，否则保留的 * 会把已取消勾选的操作一并复活。
        for (const op of catalogOps(fn)) {
          if (!represented.has(`${fn.id}.${op}`)) addOp(fn.id, op)
        }
      } else if (!represented.has(`${grant.functionId}.${grant.operationCode}`)
        && catalogOps(fn).includes(grant.operationCode)) {
        addOp(grant.functionId, grant.operationCode)
      }
    }
    await replaceRoleGrants(systemId.value, menuGrantRole.value.id, [...opMap.values()])
    menuGrantDialogVisible.value = false
    ElMessage.success('菜单授权已保存')
    await loadGrants()
  } catch (requestError) {
    if (!isAuthError(requestError)) menuGrantError.value = errorMessage(requestError)
  } finally {
    savingMenuGrants.value = false
  }
}

function openFunctionDialog(fn = null) {
  functionMode.value = fn ? 'edit' : 'create'
  functionForm.value = {
    id: fn ? String(fn.id) : '',
    code: fn?.code || '',
    name: fn?.name || '',
    description: fn?.description || '',
    operations: fn
      ? (fn.operations || []).map((operation) => ({ ...operation }))
      : [{ code: 'read', name: '查看', endpoint: '' }]
  }
  functionFormError.value = ''
  functionDialogVisible.value = true
}

function addOperationRow() {
  functionForm.value.operations.push({ code: '', name: '', endpoint: '' })
}

async function saveFunction() {
  functionFormError.value = ''
  const operations = functionForm.value.operations
    .filter((operation) => operation.code || operation.name || operation.endpoint)
    .map((operation) => ({
      code: operation.code,
      name: operation.name || operation.code,
      endpoint: operation.endpoint || null
    }))
  if (operations.some((operation) => !operation.code)) {
    functionFormError.value = '操作码不能为空'
    return
  }
  saving.value = true
  try {
    if (functionMode.value === 'create') {
      await createFunction(systemId.value, {
        code: functionForm.value.code,
        name: functionForm.value.name,
        description: functionForm.value.description,
        operations
      })
    } else {
      await updateFunction(systemId.value, functionForm.value.id, {
        name: functionForm.value.name,
        description: functionForm.value.description,
        operations
      })
    }
    functionDialogVisible.value = false
    await loadFunctions()
    ElMessage.success('功能资源已保存')
  } catch (requestError) {
    if (!isAuthError(requestError)) functionFormError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function toggleFunction(fn) {
  try {
    await setFunctionEnabled(systemId.value, fn.id, !fn.enabled)
    await loadFunctions()
  } catch (requestError) {
    if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
  }
}

async function removeFunction(fn) {
  try {
    await ElMessageBox.confirm(`软删除功能资源“${fn.name}”？已有授权会保留但不再生效。`, '软删除功能资源', {
      type: 'warning',
      confirmButtonText: '软删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await deleteFunction(systemId.value, fn.id)
    await loadFunctions()
    ElMessage.success('功能资源已软删除')
  } catch (requestError) {
    if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
  }
}

function openGrantDialog() {
  const firstFunction = functions.value[0]
  const defaultSubjectType = roles.value.length ? 'ROLE' : (users.value.length ? 'USER' : 'DEPT')
  grantForm.value = {
    functionId: firstFunction ? String(firstFunction.id) : '',
    operationCode: firstFunction?.operations?.[0]?.code || '*',
    subjectType: defaultSubjectType,
    roleId: roles.value[0] ? String(roles.value[0].id) : '',
    userId: previewUserId.value || (users.value[0] ? String(users.value[0].id) : ''),
    deptId: departments.value[0] ? String(departments.value[0].id) : '',
    description: ''
  }
  grantFormError.value = ''
  grantDialogVisible.value = true
}

function onGrantFunctionChange() {
  const operations = grantOperations.value
  if (
    grantForm.value.operationCode !== '*'
    && !operations.some((operation) => operation.code === grantForm.value.operationCode)
  ) {
    grantForm.value.operationCode = operations[0]?.code || '*'
  }
}

async function saveGrant() {
  grantFormError.value = ''
  if (!grantSubject.value) {
    grantFormError.value = '请选择完整的主体'
    return
  }
  saving.value = true
  try {
    await addGrant(systemId.value, {
      functionId: grantForm.value.functionId,
      operationCode: grantForm.value.operationCode,
      subject: grantSubject.value,
      description: grantForm.value.description
    })
    grantDialogVisible.value = false
    await loadGrants()
    ElMessage.success('授权已新增')
  } catch (requestError) {
    if (!isAuthError(requestError)) grantFormError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function removeGrant(grant) {
  try {
    await ElMessageBox.confirm('删除这条授权？', '删除授权', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await deleteGrant(systemId.value, grant.id)
    await loadGrants()
    ElMessage.success('授权已删除')
  } catch (requestError) {
    if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
  }
}

function collectMenuIds(node, set) {
  set.add(String(node.id))
  for (const child of node.children || []) collectMenuIds(child, set)
}

function openMenuDialog(menu = null, parentId = null) {
  menuMode.value = menu ? 'edit' : 'create'
  editingMenuId.value = menu ? String(menu.id) : ''
  menuForm.value = {
    parentId: menu?.parentId != null ? String(menu.parentId) : parentId != null ? String(parentId) : '0',
    code: menu?.code || '',
    name: menu?.name || '',
    type: menu?.type || 'MENU',
    path: menu?.path || '',
    component: menu?.component || '',
    icon: menu?.icon || '',
    sortOrder: menu?.sortOrder ?? 0,
    hidden: menu?.hidden ?? false,
    functionId: menu?.functionId != null ? String(menu.functionId) : '',
    operationCode: menu?.operationCode || '',
    description: menu?.description || ''
  }
  menuFormError.value = ''
  menuDialogVisible.value = true
}

function onMenuFunctionChange() {
  const operations = menuOperations.value
  if (
    menuForm.value.operationCode !== '*'
    && !operations.some((operation) => operation.code === menuForm.value.operationCode)
  ) {
    menuForm.value.operationCode = ''
  }
}

async function saveMenu() {
  menuFormError.value = ''
  const payload = {
    parentId: menuForm.value.parentId === '0' ? 0 : menuForm.value.parentId,
    code: menuForm.value.code,
    name: menuForm.value.name,
    type: menuForm.value.type,
    path: menuForm.value.path || null,
    component: menuForm.value.component || null,
    icon: menuForm.value.icon || null,
    sortOrder: menuForm.value.sortOrder,
    hidden: menuForm.value.hidden,
    functionId: menuForm.value.functionId || null,
    operationCode: menuForm.value.operationCode || null,
    description: menuForm.value.description || null
  }
  saving.value = true
  try {
    if (menuMode.value === 'create') {
      await createMenu(systemId.value, payload)
    } else {
      await updateMenu(systemId.value, editingMenuId.value, payload)
    }
    menuDialogVisible.value = false
    await loadMenus()
    ElMessage.success('菜单已保存')
  } catch (requestError) {
    if (!isAuthError(requestError)) menuFormError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

async function removeMenu(menu) {
  try {
    await ElMessageBox.confirm(`删除菜单“${menu.name}”？存在子节点时会被拒绝。`, '删除菜单', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await deleteMenu(systemId.value, menu.id)
    await loadMenus()
    ElMessage.success('菜单已删除')
  } catch (requestError) {
    if (!isAuthError(requestError)) ElMessage.error(errorMessage(requestError))
  }
}
</script>

<style scoped>
.permission-overview {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  padding: 18px 20px;
  margin-bottom: 16px;
}

.permission-overview-main {
  display: flex;
  align-items: flex-start;
  gap: 14px;
  min-width: 0;
}

.permission-overview-mark {
  display: flex;
  align-items: center;
  justify-content: center;
  flex: none;
  width: 46px;
  height: 46px;
  border-radius: 12px;
  color: var(--admin-primary);
  background: var(--admin-primary-soft);
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0.4px;
}

.permission-overview-copy {
  min-width: 0;
}

.permission-name-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

/* 菜单树层级：首列按深度逐级画竖线（每级 28px，线在每级缩进中点），深度类由行类注入、须用 :deep 穿透表格内部 DOM。 */
.permission-menu-table :deep(.permission-menu-depth-1 > td:first-child) {
  background-image: linear-gradient(to right, transparent 0, transparent 25px, var(--admin-border-strong) 25px, var(--admin-border-strong) 26px, transparent 26px);
}
.permission-menu-table :deep(.permission-menu-depth-2 > td:first-child) {
  background-image: linear-gradient(to right, transparent 0, transparent 25px, var(--admin-border-strong) 25px, var(--admin-border-strong) 26px, transparent 26px, transparent 53px, var(--admin-border-strong) 53px, var(--admin-border-strong) 54px, transparent 54px);
}
.permission-menu-table :deep(.permission-menu-depth-3 > td:first-child) {
  background-image: linear-gradient(to right, transparent 0, transparent 25px, var(--admin-border-strong) 25px, var(--admin-border-strong) 26px, transparent 26px, transparent 53px, var(--admin-border-strong) 53px, var(--admin-border-strong) 54px, transparent 54px, transparent 81px, var(--admin-border-strong) 81px, var(--admin-border-strong) 82px, transparent 82px);
}
.permission-menu-table :deep(.el-table__expand-icon) {
  color: var(--admin-text-tertiary);
}

/* 树列内容须与缩进、展开箭头同行：块级容器会掉到下一行使缩进只移动箭头、名称始终贴左。 */
.permission-menu-cell {
  display: inline-flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
  max-width: 100%;
  vertical-align: middle;
}

/* 按钮只是页内权限点，不是导航层级：名称弱化，与目录/菜单区分。 */
.permission-menu-name--button {
  color: var(--admin-text-secondary);
  font-weight: 400;
}

.permission-cell-description {
  display: -webkit-box;
  overflow: hidden;
  color: var(--admin-text-secondary);
  font-size: 12px;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 1;
}

.permission-overview-title {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.permission-overview-title h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.permission-overview-meta {
  margin-top: 4px;
  color: var(--admin-text-tertiary);
  font-size: 12px;
}

.permission-overview-description {
  margin: 6px 0 0;
  color: var(--admin-text-secondary);
  font-size: 13px;
}

.permission-overview-stats {
  display: flex;
  flex: none;
  gap: 10px;
}

.permission-stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-width: 92px;
  padding: 10px 14px;
  border: 1px solid var(--admin-border);
  border-radius: 10px;
  background: var(--admin-surface-muted);
}

.permission-stat strong {
  color: var(--admin-text);
  font-size: 20px;
  font-weight: 600;
  line-height: 1.2;
}

.permission-stat span {
  margin-top: 2px;
  color: var(--admin-text-tertiary);
  font-size: 11px;
}

.permission-tabs-card {
  padding: 4px 18px 18px;
}

.permission-tab-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.permission-tab-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 20px;
  height: 18px;
  padding: 0 6px;
  border-radius: 9px;
  color: var(--admin-text-tertiary);
  background: var(--admin-surface-muted);
  font-size: 11px;
  line-height: 1;
}

.permission-tab-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.permission-tab-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.permission-toolbar-label {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.permission-role-select,
.permission-user-select,
.permission-grant-search {
  width: 240px;
}

.permission-subject-filter {
  width: 180px;
}

.permission-form {
  margin-top: 8px;
  margin-bottom: 8px;
}

.permission-subheader {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 12px 0 8px;
  font-weight: 600;
}

.permission-subject-preview {
  color: var(--el-color-primary);
  word-break: break-all;
}

.permission-preview {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.permission-preview-section {
  padding-top: 8px;
}

.permission-preview-title {
  margin: 0 0 8px;
  font-size: 14px;
  font-weight: 600;
}
</style>
