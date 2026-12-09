<template>
  <el-tag :type="tag.type" effect="light" round>{{ tag.text }}</el-tag>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  enabled: { type: Boolean, default: false },
  locked: { type: Boolean, default: false },
  archived: { type: Boolean, default: false }
})

const tag = computed(() => {
  if (props.archived) return { text: '归档', type: 'info' }
  if (props.locked) return { text: '锁定', type: 'warning' }
  if (props.enabled) return { text: '启用', type: 'success' }
  return { text: '禁用', type: 'info' }
})
</script>
