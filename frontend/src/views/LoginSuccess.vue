<template>
  <div class="page-center">
    <div class="card" style="text-align: center;">
      <div class="login-success-icon">✓</div>
      <h1 class="card-title" style="text-align:center;">登录成功</h1>
      <p class="card-subtitle">
        您已完成身份验证。<br />
        如果未自动跳转，请点击下方按钮。
      </p>

      <div class="msg-success">认证已完成</div>

      <button class="btn btn-primary" @click="goToSp">
        进入应用 →
      </button>
    </div>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'

const router = useRouter()

function goToSp() {
  // Navigate to the SP home (which could be the hash-route SP or the static SP)
  window.location.href = '/sp/index.html'
}
</script>
