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

/**
 * Determine if an auth source is INLINE (password-based) or REDIRECT (external IdP).
 * INLINE types: PASSWORD, OTP, PIN, etc.
 * REDIRECT types: OIDC, SAML, CAS, SOCIAL, etc.
 */
const INLINE_TYPES = new Set([
  'PASSWORD', 'OTP', 'PIN', 'SMS', 'EMAIL_CODE',
  'CERTIFICATE', 'WEBAUTHN', 'TOTP'
])

function isInline(src) {
  return INLINE_TYPES.has(src.authType)
}

function iconClass(src) {
  if (src.authType === 'PASSWORD') return 'password'
  if (src.authType === 'OIDC' || src.authType === 'MOCK_OIDC') return 'oidc'
  return 'external'
}

function iconEmoji(src) {
  if (src.authType === 'PASSWORD') return '🔑'
  if (src.authType === 'OIDC' || src.authType === 'MOCK_OIDC') return '🌐'
  if (src.authType === 'SMS') return '📱'
  if (src.authType === 'EMAIL_CODE') return '✉️'
  if (src.authType === 'WEBAUTHN') return '🛡️'
  return '🔗'
}

function badgeClass(src) {
  return isInline(src) ? 'inline' : 'redirect'
}
</script>
