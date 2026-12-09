<template>
  <span>
    <template v-for="(part, index) in parts" :key="index">
      <mark v-if="part.match" class="org-highlight">{{ part.text }}</mark>
      <template v-else>{{ part.text }}</template>
    </template>
  </span>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  text: { type: [String, Number], default: '' },
  keyword: { type: String, default: '' }
})

const parts = computed(() => {
  const text = String(props.text ?? '')
  const keyword = props.keyword.trim()
  if (!keyword) {
    return [{ text, match: false }]
  }
  const lowerText = text.toLowerCase()
  const lowerKeyword = keyword.toLowerCase()
  const result = []
  let cursor = 0
  let index = lowerText.indexOf(lowerKeyword)
  while (index >= 0) {
    if (index > cursor) {
      result.push({ text: text.slice(cursor, index), match: false })
    }
    result.push({ text: text.slice(index, index + keyword.length), match: true })
    cursor = index + keyword.length
    index = lowerText.indexOf(lowerKeyword, cursor)
  }
  if (cursor < text.length) {
    result.push({ text: text.slice(cursor), match: false })
  }
  return result.length ? result : [{ text, match: false }]
})
</script>

<style scoped>
.org-highlight {
  padding: 0 1px;
  border-radius: 2px;
  background: #fff1b8;
  color: inherit;
}
</style>
