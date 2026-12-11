<template>
  <div
    class="admin-shell"
    :class="{ 'is-collapsed': collapsed, 'is-mobile-open': mobileOpen }"
  >
    <AdminSidebar :collapsed="collapsed" @navigate="closeMobile" />

    <div class="admin-main">
      <AdminTopbar
        :collapsed="collapsed"
        :operator-name="operatorName"
        @toggle-collapse="toggleCollapse"
        @toggle-mobile="toggleMobile"
        @logout="$emit('logout')"
      />
      <main class="admin-content">
        <RouterView />
      </main>
    </div>

    <div class="admin-mobile-mask" @click="closeMobile"></div>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, RouterView } from 'vue-router'
import AdminSidebar from './AdminSidebar.vue'
import AdminTopbar from './AdminTopbar.vue'

defineProps({
  operatorName: { type: String, default: '' }
})

defineEmits(['logout'])

const COLLAPSE_KEY = 'identity_hub_admin_sidebar_collapsed'
const route = useRoute()
const collapsed = ref(false)
const mobileOpen = ref(false)

onMounted(() => {
  collapsed.value = localStorage.getItem(COLLAPSE_KEY) === '1'
})

watch(
  () => route.path,
  () => {
    mobileOpen.value = false
  }
)

function toggleCollapse() {
  collapsed.value = !collapsed.value
  localStorage.setItem(COLLAPSE_KEY, collapsed.value ? '1' : '0')
}

function toggleMobile() {
  mobileOpen.value = !mobileOpen.value
}

function closeMobile() {
  mobileOpen.value = false
}
</script>
