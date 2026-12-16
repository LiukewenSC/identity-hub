<template>
  <div>
    <h1>我的应用</h1>
    <el-alert
      v-if="launchError"
      :title="launchError"
      type="warning"
      show-icon
    />
    <el-alert
      v-if="error"
      :title="error"
      type="error"
      :closable="false"
      show-icon
    />
    <el-empty
      v-if="!loading && !error && applications.length === 0"
      description="暂无可访问的应用，请联系管理员授权。"
    />
    <div v-else class="application-grid">
      <el-card
        v-for="app in applications"
        :key="app.applicationPluginInstanceId"
        class="application-card"
        :class="{ 'application-card--launchable': app.launchable }"
        :tabindex="app.launchable ? 0 : -1"
        :role="app.launchable ? 'button' : undefined"
        shadow="hover"
        @click="launchApplication(app)"
        @keydown.enter.prevent="launchApplication(app)"
        @keydown.space.prevent="launchApplication(app)"
      >
        <img
          v-if="!iconFailed(app)"
          :src="applicationIconUrl(app)"
          :alt="app.name"
          loading="lazy"
          class="application-icon"
          @error="markIconFailed(app)"
        />
        <div class="application-name">{{ app.name }}</div>
        <div class="application-plugin">
          {{ app.pluginDisplayName || app.applicationPluginId }}
        </div>
        <div v-if="!app.launchable" class="application-launch-hint">
          暂不支持跳转
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { applicationIconUrl, errorMessage, listApplications } from '../api.js'

const route = useRoute()
const router = useRouter()
const applications = ref([])
// 图片取流失败只隐藏该项图片：列表数据与名称文字展示不受影响。
const failedIcons = ref({})
const loading = ref(true)
const error = ref('')
const launchError = ref('')

// 启动拒绝的归一化标记只映射为固定提示文案，不回显任何应用配置内容。
const LAUNCH_ERROR_MESSAGES = {
  APP_ACCESS_DENIED: '无权访问该应用，请联系管理员授权。',
  APP_NOT_FOUND: '该应用当前不可用，请联系管理员确认。',
  LAUNCH_UNSUPPORTED: '该应用暂不支持从门户直接跳转。',
  LAUNCH_FAILED: '应用跳转失败，请稍后重试。'
}

function iconFailed(app) {
  return !!failedIcons.value[app.applicationPluginInstanceId]
}

function markIconFailed(app) {
  failedIcons.value = { ...failedIcons.value, [app.applicationPluginInstanceId]: true }
}

function consumeLaunchError() {
  const code = route.query.launchError
  if (typeof code !== 'string' || !code) {
    return
  }
  launchError.value = LAUNCH_ERROR_MESSAGES[code] || '应用跳转失败，请稍后重试。'
  // 标记消费后从地址栏去掉，避免刷新页面时反复提示同一次失败。
  router.replace({ path: route.path, query: {} }).catch(() => {})
}

// 整页导航到服务端启动端点：目标地址只由服务端解析并 302 下发，
// 不能用 axios 请求（会跟随跨站重定向且拿不到可导航的响应）。
// 可启动磁贴同时支持键盘：模板中 tabindex/role 仅对 launchable 渲染，Enter/Space 与点击共用本函数。
function launchApplication(app) {
  if (!app.launchable) {
    return
  }
  window.location.href = `/api/portal/v1/applications/${encodeURIComponent(app.applicationPluginInstanceId)}/launch`
}

onMounted(async () => {
  consumeLaunchError()
  try {
    const response = await listApplications()
    applications.value = response.data?.data || []
  } catch (requestError) {
    error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.application-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 16px;
}
.application-icon {
  width: 40px;
  height: 40px;
  object-fit: contain;
  margin-bottom: 8px;
}
.application-card {
  cursor: default;
}
.application-card--launchable {
  cursor: pointer;
}
.application-card--launchable:focus-visible {
  outline: 2px solid var(--el-color-primary, #409eff);
  outline-offset: 2px;
}
.application-name {
  font-weight: 600;
  margin-bottom: 8px;
}
.application-plugin {
  color: #909399;
  font-size: 13px;
}
.application-launch-hint {
  color: #c0c4cc;
  font-size: 12px;
  margin-top: 8px;
}
</style>
