<template>
  <article class="admin-card instance-card" @click="$emit('enter')">
    <div class="instance-card-head">
      <img v-if="iconUrl && !iconLoadFailed" :src="iconUrl" :alt="title" class="instance-card-icon" @error="iconLoadFailed = true" />
      <span v-else class="instance-card-mark">{{ markText }}</span>
      <div class="admin-primary-cell" style="min-width: 0; flex: 1">
        <span class="admin-primary-text instance-card-title">{{ title }}</span>
        <span class="admin-secondary-text instance-card-title">{{ subtitle }}</span>
      </div>
      <span @click.stop>
        <el-switch :model-value="enabled" :disabled="!canToggle" @change="$emit('toggle', $event)" />
      </span>
    </div>

    <div class="instance-card-facts">
      <div v-if="pluginLabel" class="admin-inline-tags">
        <el-tag size="small" effect="plain">{{ pluginLabel }}</el-tag>
      </div>
      <div v-for="fact in facts" :key="fact.label" class="instance-card-fact">
        <span class="instance-card-fact-label">{{ fact.label }}</span>
        <span class="instance-card-fact-value">{{ fact.value }}</span>
      </div>
    </div>

    <div v-if="warning" class="instance-card-warning">{{ warning }}</div>

    <div class="instance-card-foot">
      <span class="admin-secondary-text">{{ enabled ? '已启用' : '已禁用' }}</span>
      <span @click.stop>
        <el-button link type="primary" size="small" @click="$emit('enter')">进入配置</el-button>
        <el-dropdown v-if="canDelete" trigger="click" @command="handleCommand">
          <el-button link size="small">
            更多
            <el-icon><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </span>
    </div>
  </article>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { ArrowDown } from '@element-plus/icons-vue'

const props = defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' },
  mark: { type: String, default: '' },
  pluginLabel: { type: String, default: '' },
  enabled: { type: Boolean, default: false },
  iconUrl: { type: String, default: '' },
  warning: { type: String, default: '' },
  facts: { type: Array, default: () => [] },
  // 启停开关与删除菜单的可见性由父页面按当前用户操作传入（缺省放行保持既有行为）。
  canToggle: { type: Boolean, default: true },
  canDelete: { type: Boolean, default: true }
})

const emit = defineEmits(['enter', 'toggle', 'delete'])

// 图片取流失败时回退文字标记；地址变化（上传/清除后刷新）时重新尝试加载。
const iconLoadFailed = ref(false)
watch(() => props.iconUrl, () => {
  iconLoadFailed.value = false
})

// 卡片标记取插件名/标识前两位大写，仅作视觉识别，不参与业务语义。
const markText = computed(() => (props.mark || props.pluginLabel || '?').slice(0, 2).toUpperCase())

function handleCommand(command) {
  if (command === 'delete') emit('delete')
}
</script>

<style scoped>
.instance-card-icon {
  width: 40px;
  height: 40px;
  border-radius: 8px;
  object-fit: contain;
  flex: none;
}
</style>
