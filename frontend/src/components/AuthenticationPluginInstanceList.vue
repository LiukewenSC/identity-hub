<template>
  <div class="authentication-plugin-instance-list">
    <button
      v-for="src in instances"
      :key="src.authenticationPluginInstanceId"
      class="authentication-plugin-instance-btn"
      @click="$emit('select', src)"
    >
      <span :class="['authentication-plugin-instance-icon', iconClass(src), { 'has-image': !iconFailed(src) }]">
        <img
          v-if="!iconFailed(src)"
          :src="authenticationSourceIconUrl(src)"
          :alt="src.name"
          class="authentication-plugin-instance-icon-img"
          @error="markIconFailed(src)"
        />
        <span v-else>{{ iconEmoji(src) }}</span>
      </span>
      <span class="authentication-plugin-instance-name">{{ src.name }}</span>
      <span :class="['authentication-plugin-instance-badge', badgeClass(src)]">
        {{ isInline(src) ? '页内认证' : '跳转认证' }}
      </span>
    </button>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { authenticationSourceIconUrl } from '../api/login.js'

defineProps({
  instances: {
    type: Array,
    default: () => []
  }
})

defineEmits(['select'])

// 图片取流失败的实例进入回退集合：只影响该项图标展示，不影响列表数据与选择流程。
const failedIcons = ref({})

function iconFailed(src) {
  return !!failedIcons.value[src.authenticationPluginInstanceId]
}

function markIconFailed(src) {
  failedIcons.value = { ...failedIcons.value, [src.authenticationPluginInstanceId]: true }
}

// 后端认证源类型只使用 INLINE 与 REDIRECT 两种契约值。
function isInline(src) {
  return src.authType === 'INLINE'
}

// 根据认证源所属插件标识选择图标样式（实例标识仅对内置 password/oidc 作快捷兜底）。
function iconClass(src) {
  if (src.authenticationPluginInstanceId === 'password' || src.authenticationPluginId === 'system_plugin_password') return 'password'
  if (src.authenticationPluginInstanceId === 'oidc' || src.authenticationPluginId === 'system_plugin_oidc') return 'oidc'
  if (src.authenticationPluginId === 'system_plugin_email_code') return 'email'
  if (src.authenticationPluginId === 'system_plugin_saml') return 'saml'
  if (src.authenticationPluginId === 'system_plugin_sms_code') return 'sms'
  return 'external'
}

// 根据认证源所属插件标识选择展示图标；公开列表 authType 只有 INLINE/REDIRECT，无法据此区分插件类型。
function iconEmoji(src) {
  if (src.authenticationPluginInstanceId === 'password' || src.authenticationPluginId === 'system_plugin_password') return '🔑'
  if (src.authenticationPluginInstanceId === 'oidc' || src.authenticationPluginId === 'system_plugin_oidc') return '🌐'
  if (src.authenticationPluginId === 'system_plugin_email_code') return '✉️'
  if (src.authenticationPluginId === 'system_plugin_saml') return '🛡️'
  if (src.authenticationPluginId === 'system_plugin_sms_code') return '📱'
  return '🔗'
}

// 根据内联或跳转类型返回徽标样式。
function badgeClass(src) {
  return isInline(src) ? 'inline' : 'redirect'
}
</script>
