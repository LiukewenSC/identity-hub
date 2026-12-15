<template>
  <div>
    <h1>个人信息</h1>
    <el-alert
      v-if="error"
      :title="error"
      type="error"
      :closable="false"
      show-icon
    />
    <el-card v-if="!loading" class="profile-card">
      <div class="profile-main">
        <img
          v-if="me.avatarFileId"
          :src="myAvatarUrl(me.avatarFileId)"
          alt="头像"
          class="profile-avatar"
        />
        <el-avatar v-else :size="72">{{ initial }}</el-avatar>
        <div class="profile-info">
          <div class="profile-name">{{ me.name || me.sub }}</div>
          <div class="profile-sub">工号：{{ me.sub }}</div>
        </div>
      </div>
      <div class="profile-actions">
        <el-upload
          :http-request="handleUpload"
          :before-upload="beforeUpload"
          accept="image/png,image/jpeg,image/webp"
          :show-file-list="false"
        >
          <el-button type="primary" :loading="uploading">更换头像</el-button>
        </el-upload>
        <span class="profile-hint">支持 PNG / JPEG / WebP，大小不超过 5 MiB。</span>
      </div>
      <p class="profile-note">其余账号信息（密码、邮箱、手机号）暂不支持自助修改，如需变更请联系管理员。</p>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { errorMessage, getMe, myAvatarUrl, uploadMyAvatar } from '../api.js'

const me = ref({})
const loading = ref(true)
const uploading = ref(false)
const error = ref('')

const initial = computed(() => {
  const text = me.value.name || me.value.sub || '?'
  return text.slice(0, 1).toUpperCase()
})

onMounted(loadMe)

async function loadMe() {
  try {
    const response = await getMe()
    me.value = response.data?.data || {}
  } catch (requestError) {
    error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
}

function beforeUpload(file) {
  const allowed = ['image/png', 'image/jpeg', 'image/webp']
  if (!allowed.includes(file.type)) {
    ElMessage.error('仅支持 PNG、JPEG、WebP 图片。')
    return false
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('头像大小不能超过 5 MiB。')
    return false
  }
  return true
}

async function handleUpload(options) {
  uploading.value = true
  try {
    await uploadMyAvatar(options.file)
    ElMessage.success('头像已更换。')
    await loadMe()
    // 通知门户顶栏（App.vue）同步刷新头像，不依赖页面跳转或整页刷新。
    window.dispatchEvent(new CustomEvent('portal-avatar-changed', {
      detail: { avatarFileId: me.value.avatarFileId || null },
    }))
    options.onSuccess()
  } catch (requestError) {
    ElMessage.error(errorMessage(requestError))
    options.onError(requestError)
  } finally {
    uploading.value = false
  }
}
</script>

<style scoped>
.profile-card {
  max-width: 640px;
}
.profile-main {
  display: flex;
  align-items: center;
  gap: 20px;
  margin-bottom: 20px;
}
.profile-avatar {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  object-fit: cover;
}
.profile-name {
  font-size: 18px;
  font-weight: 600;
}
.profile-sub {
  color: #909399;
  font-size: 13px;
  margin-top: 4px;
}
.profile-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}
.profile-hint {
  color: #909399;
  font-size: 13px;
}
.profile-note {
  color: #909399;
  font-size: 13px;
  margin: 16px 0 0;
}
</style>
