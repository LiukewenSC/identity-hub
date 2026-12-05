<template>
  <div class="auth-source-list">
    <button
      v-for="src in authSources"
      :key="src.enterpriseAuthId"
      class="auth-source-btn"
      @click="$emit('select', src)"
    >
      <span :class="['auth-source-icon', iconClass(src)]">
        {{ iconEmoji(src) }}
      </span>
      <span class="auth-source-name">{{ src.name }}</span>
      <span :class="['auth-source-badge', badgeClass(src)]">
        {{ isInline(src) ? 'inline' : 'redirect' }}
      </span>
    </button>
  </div>
</template>

<script setup>
defineProps({
  authSources: {
    type: Array,
    default: () => []
  }
})

defineEmits(['select'])

// 后端认证源类型只使用 INLINE 与 REDIRECT 两种契约值。
function isInline(src) {
  return src.authType === 'INLINE'
}

// 根据认证源业务 ID 选择图标样式。
function iconClass(src) {
  if (src.enterpriseAuthId === 'password' || src.authenticationPluginId === 'system_plugin_password') return 'password'
  if (src.enterpriseAuthId === 'oidc' || src.authenticationPluginId === 'system_plugin_oidc') return 'oidc'
  return 'external'
}

// 根据认证源业务 ID 选择展示图标。
function iconEmoji(src) {
  if (src.enterpriseAuthId === 'password' || src.authenticationPluginId === 'system_plugin_password') return '🔑'
  if (src.enterpriseAuthId === 'oidc' || src.authenticationPluginId === 'system_plugin_oidc') return '🌐'
  if (src.authType === 'SMS') return '📱'
  if (src.authType === 'EMAIL_CODE') return '✉️'
  if (src.authType === 'WEBAUTHN') return '🛡️'
  return '🔗'
}

// 根据内联或跳转类型返回徽标样式。
function badgeClass(src) {
  return isInline(src) ? 'inline' : 'redirect'
}
</script>
