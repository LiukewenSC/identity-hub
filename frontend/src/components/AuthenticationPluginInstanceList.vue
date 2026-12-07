<template>
  <div class="authentication-plugin-instance-list">
    <button
      v-for="src in instances"
      :key="src.authenticationPluginInstanceId"
      class="authentication-plugin-instance-btn"
      @click="$emit('select', src)"
    >
      <span :class="['authentication-plugin-instance-icon', iconClass(src)]">
        {{ iconEmoji(src) }}
      </span>
      <span class="authentication-plugin-instance-name">{{ src.name }}</span>
      <span :class="['authentication-plugin-instance-badge', badgeClass(src)]">
        {{ isInline(src) ? 'inline' : 'redirect' }}
      </span>
    </button>
  </div>
</template>

<script setup>
defineProps({
  instances: {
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
  if (src.authenticationPluginInstanceId === 'password' || src.authenticationPluginId === 'system_plugin_password') return 'password'
  if (src.authenticationPluginInstanceId === 'oidc' || src.authenticationPluginId === 'system_plugin_oidc') return 'oidc'
  if (src.authenticationPluginId === 'system_plugin_email_code') return 'email'
  return 'external'
}

// 根据认证源业务 ID 选择展示图标。
function iconEmoji(src) {
  if (src.authenticationPluginInstanceId === 'password' || src.authenticationPluginId === 'system_plugin_password') return '🔑'
  if (src.authenticationPluginInstanceId === 'oidc' || src.authenticationPluginId === 'system_plugin_oidc') return '🌐'
  if (src.authenticationPluginId === 'system_plugin_email_code') return '✉️'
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
