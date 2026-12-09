<template>
  <div class="auth-gate">
    <section class="auth-gate-brand">
      <div class="auth-gate-brand-inner">
        <div class="auth-gate-logo">IH</div>
        <p class="auth-gate-eyebrow">Identity Hub</p>
        <h1>统一身份认证中枢</h1>
        <p class="auth-gate-lead">账号、认证、授权、应用与审计，在一个管理面内完成。</p>
        <ul class="auth-gate-features">
          <li>5A 侧栏导航，能力扩展不再堆横向 Tab</li>
          <li>组织树与人员列表同屏协作</li>
          <li>认证源、应用实例和通知源统一管理</li>
        </ul>
      </div>
    </section>

    <section class="auth-gate-panel">
      <div class="auth-gate-card">
        <div class="auth-gate-card-header">
          <h2>管理令牌</h2>
          <p>请输入 <code>IDENTITY_HUB_ADMIN_TOKEN</code> 配置的令牌。</p>
        </div>

        <el-alert
          v-if="error"
          class="auth-gate-alert"
          :title="error"
          type="error"
          :closable="false"
          show-icon
        />
        <el-alert
          v-if="disabledMessage"
          class="auth-gate-alert"
          :title="disabledMessage"
          type="warning"
          :closable="false"
          show-icon
        />

        <el-input
          v-model="tokenInput"
          type="password"
          size="large"
          show-password
          placeholder="X-Admin-Token"
          autocomplete="current-password"
          @keyup.enter="submit"
        />

        <el-button
          class="auth-gate-submit"
          type="primary"
          size="large"
          :disabled="!tokenInput.trim()"
          @click="submit"
        >
          进入管理面
        </el-button>

        <button class="auth-gate-link" type="button" @click="$emit('forget')">
          清除已保存令牌
        </button>

        <p class="auth-gate-hint">令牌只保存在当前标签页的 sessionStorage，关闭标签页后失效。</p>
      </div>
    </section>
  </div>
</template>

<script setup>
import { ref } from 'vue'

defineProps({
  error: { type: String, default: '' },
  disabledMessage: { type: String, default: '' }
})

const emit = defineEmits(['submit', 'forget'])

const tokenInput = ref('')

function submit() {
  const token = tokenInput.value.trim()
  if (!token) return
  emit('submit', token)
  tokenInput.value = ''
}
</script>

<style scoped>
.auth-gate {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(420px, 0.9fr);
  min-height: 100vh;
  background: var(--admin-surface);
}

.auth-gate-brand {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  padding: 56px;
  color: #fff;
  background:
    radial-gradient(circle at 18% 18%, rgba(255, 255, 255, 0.16), transparent 32%),
    radial-gradient(circle at 82% 76%, rgba(110, 168, 254, 0.28), transparent 38%),
    linear-gradient(145deg, #0f2f6d 0%, #1a6dff 58%, #6ea8fe 100%);
}

.auth-gate-brand::after {
  content: "";
  position: absolute;
  right: -120px;
  bottom: -160px;
  width: 420px;
  height: 420px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 50%;
  box-shadow: 0 0 0 42px rgba(255, 255, 255, 0.05), 0 0 0 84px rgba(255, 255, 255, 0.03);
}

.auth-gate-brand-inner {
  position: relative;
  z-index: 1;
  width: min(520px, 100%);
}

.auth-gate-logo {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 48px;
  height: 48px;
  margin-bottom: 28px;
  border: 1px solid rgba(255, 255, 255, 0.28);
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.12);
  font-size: 16px;
  font-weight: 700;
  letter-spacing: -0.03em;
  backdrop-filter: blur(8px);
}

.auth-gate-eyebrow {
  margin: 0 0 10px;
  color: rgba(255, 255, 255, 0.7);
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.auth-gate-brand h1 {
  margin: 0;
  font-size: clamp(30px, 3vw, 44px);
  font-weight: 700;
  letter-spacing: -0.04em;
  line-height: 1.15;
}

.auth-gate-lead {
  max-width: 420px;
  margin: 18px 0 0;
  color: rgba(255, 255, 255, 0.78);
  font-size: 15px;
  line-height: 1.7;
}

.auth-gate-features {
  margin: 32px 0 0;
  padding: 0;
  list-style: none;
}

.auth-gate-features li {
  position: relative;
  padding-left: 18px;
  color: rgba(255, 255, 255, 0.78);
  font-size: 13px;
}

.auth-gate-features li + li {
  margin-top: 10px;
}

.auth-gate-features li::before {
  content: "";
  position: absolute;
  left: 0;
  top: 7px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.72);
}

.auth-gate-panel {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 48px;
  background: var(--admin-surface);
}

.auth-gate-card {
  width: min(380px, 100%);
}

.auth-gate-card-header h2 {
  margin: 0;
  font-size: 24px;
  letter-spacing: -0.03em;
}

.auth-gate-card-header p {
  margin: 8px 0 24px;
  color: var(--admin-text-secondary);
  font-size: 13px;
}

.auth-gate-card-header code {
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--admin-surface-muted);
  font-size: 12px;
}

.auth-gate-alert {
  margin-bottom: 14px;
}

.auth-gate-submit {
  width: 100%;
  margin-top: 16px;
}

.auth-gate-link {
  display: block;
  margin: 16px auto 0;
  border: 0;
  background: none;
  color: var(--admin-text-secondary);
  font-size: 12px;
  text-decoration: underline;
  cursor: pointer;
}

.auth-gate-hint {
  margin: 22px 0 0;
  color: var(--admin-text-tertiary);
  font-size: 11px;
  line-height: 1.6;
}

@media (max-width: 900px) {
  .auth-gate {
    grid-template-columns: 1fr;
  }

  .auth-gate-brand {
    min-height: 240px;
    padding: 36px;
  }

  .auth-gate-features {
    display: none;
  }

  .auth-gate-panel {
    padding: 36px 22px 48px;
  }
}
</style>
