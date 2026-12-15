<template>
  <div>
    <h1>我的应用</h1>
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
        shadow="hover"
      >
        <img
          v-if="app.iconFileId"
          :src="applicationIconUrl(app)"
          :alt="app.name"
          class="application-icon"
        />
        <div class="application-name">{{ app.name }}</div>
        <div class="application-plugin">
          {{ app.pluginDisplayName || app.applicationPluginId }}
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { applicationIconUrl, errorMessage, listApplications } from '../api.js'

const applications = ref([])
const loading = ref(true)
const error = ref('')

onMounted(async () => {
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
.application-name {
  font-weight: 600;
  margin-bottom: 8px;
}
.application-plugin {
  color: #909399;
  font-size: 13px;
}
</style>
