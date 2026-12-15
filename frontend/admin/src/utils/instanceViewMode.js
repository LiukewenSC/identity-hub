import { ref } from 'vue'

const VIEW_MODE_KEY = 'identity_hub_admin_instance_view_mode'

// 实例列表显示模式跨页面共用一份持久化偏好：默认列表，卡片为可选模式。
export const instanceViewMode = ref(localStorage.getItem(VIEW_MODE_KEY) === 'card' ? 'card' : 'list')

export function setInstanceViewMode(mode) {
  instanceViewMode.value = mode === 'card' ? 'card' : 'list'
  localStorage.setItem(VIEW_MODE_KEY, instanceViewMode.value)
}
