<template>
  <div class="page-center">
    <div class="card" style="text-align: center;">
      <div style="font-size: 3rem; margin-bottom: 16px;">✅</div>
      <h1 class="card-title" style="text-align:center;">Login Successful</h1>
      <p class="card-subtitle">
        You have been authenticated successfully.<br />
        If you are not redirected automatically, click below.
      </p>

      <div class="msg-success">Authentication complete</div>

      <button class="btn btn-primary" @click="goToSp">
        Go to Application →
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
