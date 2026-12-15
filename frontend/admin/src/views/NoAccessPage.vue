<template>
  <div class="admin-placeholder">
    <div class="admin-placeholder-card admin-card">
      <div class="admin-placeholder-body">
        <h1 class="admin-page-title">暂无可用菜单</h1>
        <p class="admin-page-description">
          当前账号尚未被授予管理端功能权限，请联系系统管理员分配角色后再进入。
        </p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.admin-placeholder {
  display: flex;
  justify-content: center;
}

.admin-placeholder-card {
  display: flex;
  gap: 18px;
  width: min(720px, 100%);
  padding: 28px;
}
</style>
