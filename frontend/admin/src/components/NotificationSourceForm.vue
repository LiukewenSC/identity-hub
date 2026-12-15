<template>
  <el-form class="admin-form" @submit.prevent="submit">
    <div v-if="error" class="admin-error">{{ error }}</div>

    <section class="admin-section">
      <h3>基础信息</h3>

      <div class="admin-field">
        <label for="notification-instance-id">实例 ID <span class="admin-required">*</span></label>
        <input
          id="notification-instance-id"
          v-model="form.notificationPluginInstanceId"
          type="text"
          :readonly="mode === 'edit'"
          placeholder="例如 corp-smtp"
        />
        <p class="admin-hint">创建后不可修改；启用/禁用只在列表行操作。</p>
      </div>

      <div class="admin-field">
        <label for="notification-plugin">通知插件 <span class="admin-required">*</span></label>
        <select
          v-if="mode === 'create'"
          id="notification-plugin"
          :value="form.notificationPluginId"
          @change="onPluginChange"
        >
          <option value="">请选择通知插件</option>
          <option
            v-for="plugin in plugins"
            :key="plugin.notificationPluginId"
            :value="plugin.notificationPluginId"
          >
            {{ plugin.displayName }} ({{ plugin.notificationPluginId }})
            <template v-if="plugin.schemaStatus !== 'OK'"> · 配置描述不可用</template>
          </option>
        </select>
        <input v-else id="notification-plugin" type="text" :value="form.notificationPluginId" readonly />
        <p v-if="mode === 'edit'" class="admin-hint">插件类型创建后不可修改。</p>
      </div>

      <div class="admin-field">
        <label for="notification-name">名称 <span class="admin-required">*</span></label>
        <input id="notification-name" v-model="form.name" type="text" placeholder="例如 企业 SMTP" />
      </div>
    </section>

    <section class="admin-section">
      <h3>插件配置</h3>

      <div v-if="!selectedPlugin" class="admin-hint">请选择通知插件。</div>
      <div v-else-if="!schemaAvailable" class="admin-warning">
        该插件的配置描述不可用（{{ selectedPlugin.schemaStatus }}），无法编辑插件私有配置。
      </div>
      <template v-else>
        <p v-if="selectedPlugin.configSchema.title" class="admin-section-subtitle">
          {{ selectedPlugin.configSchema.title }}
        </p>
        <template v-for="field in selectedPlugin.configSchema.fields" :key="field.key">
          <DynamicField
            :field="field"
            v-model="form.configValues[field.key]"
            :secret-configured="!!secretStates[field.key]"
            :disabled="!!clearSecrets[field.key]"
          />
          <label v-if="canClearSecret(field)" class="admin-checkbox">
            <input v-model="clearSecrets[field.key]" type="checkbox" />
            <span>清除已保存的密钥</span>
          </label>
        </template>
      </template>
    </section>

    <div class="admin-form-actions">
      <button type="button" class="admin-btn admin-btn-outline" @click="$emit('cancel')">取消</button>
      <button v-if="hasOperation('notification-source', mode === 'create' ? 'create' : 'update')" type="submit" class="admin-btn admin-btn-primary" :disabled="saving || !canSave">
        {{ saving ? '保存中…' : '保存' }}
      </button>
    </div>
  </el-form>
</template>

<script setup>
import { hasOperation } from '../permissions.js'
import { computed, reactive, watch } from 'vue'
import DynamicField from './DynamicField.vue'

const props = defineProps({
  plugins: { type: Array, default: () => [] },
  source: { type: Object, default: null },
  mode: { type: String, default: 'create' },
  presetPluginId: { type: String, default: '' },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['submit', 'cancel'])

const form = reactive({
  notificationPluginInstanceId: '',
  notificationPluginId: '',
  name: '',
  configValues: {}
})

// 记录每个可选密钥字段是否被显式清除；勾选后提交 null，而不是省略字段。
const clearSecrets = reactive({})

const selectedPlugin = computed(() => {
  return props.plugins.find((plugin) => plugin.notificationPluginId === form.notificationPluginId) || null
})

const schemaAvailable = computed(() => {
  return selectedPlugin.value?.schemaStatus === 'OK' && !!selectedPlugin.value.configSchema
})

const secretStates = computed(() => props.source?.secretStates || {})

// 只有可选且已经配置的密钥才展示清除入口；必填密钥仍由后端拒绝清除。
function canClearSecret(field) {
  return field.secret && !field.required && !!secretStates.value[field.key]
}

const canSave = computed(() => {
  if (!form.name.trim() || !form.notificationPluginInstanceId.trim()) return false
  if (!form.notificationPluginId) return false
  if (props.mode === 'create' && !schemaAvailable.value) return false
  return true
})

watch(
  () => [props.mode, props.source, props.plugins, props.presetPluginId],
  () => initialize(),
  { immediate: true, deep: true }
)

// 表单初始化：编辑模式用详情回填；创建模式优先使用分组传入的插件。
function initialize() {
  if (props.mode === 'edit' && props.source) {
    form.notificationPluginInstanceId = props.source.notificationPluginInstanceId
    form.notificationPluginId = props.source.notificationPluginId
    form.name = props.source.name
    resetConfig(props.source.configValues || {}, props.source.notificationPluginId)
    return
  }

  const preset = props.plugins.find((plugin) => plugin.notificationPluginId === props.presetPluginId)
  const firstPlugin = preset?.schemaStatus === 'OK'
    ? preset
    : (props.plugins.find((plugin) => plugin.schemaStatus === 'OK') || props.plugins[0] || null)
  form.notificationPluginInstanceId = ''
  form.notificationPluginId = firstPlugin?.notificationPluginId || ''
  form.name = ''
  resetConfig({}, form.notificationPluginId)
}

// 按插件 schema 重置 configValues：密钥占位为空，布尔无默认值时保持未设置。
function resetConfig(existingValues, pluginId) {
  form.configValues = {}
  for (const key of Object.keys(clearSecrets)) {
    delete clearSecrets[key]
  }
  for (const field of fieldsFor(pluginId)) {
    if (field.secret) {
      form.configValues[field.key] = ''
      clearSecrets[field.key] = false
    } else if (existingValues[field.key] !== undefined && existingValues[field.key] !== null) {
      form.configValues[field.key] = cloneValue(existingValues[field.key])
    } else {
      form.configValues[field.key] = defaultValueFor(field)
    }
  }
}

function fieldsFor(pluginId) {
  const plugin = props.plugins.find((item) => item.notificationPluginId === pluginId)
  return plugin?.configSchema?.fields || []
}

function defaultValueFor(field) {
  if (field.defaultValue !== undefined && field.defaultValue !== null) {
    return cloneValue(field.defaultValue)
  }
  // 没有 schema 默认值时，boolean 保持“未操作”，提交时省略该字段。
  if (field.type === 'boolean') return undefined
  if (field.type === 'number') return null
  if (field.type === 'multiselect' || field.type === 'string-list') return []
  return ''
}

function cloneValue(value) {
  return Array.isArray(value) ? [...value] : value
}

function onPluginChange(event) {
  form.notificationPluginId = event.target.value
  resetConfig({}, form.notificationPluginId)
}

// 提交时只发送 schema 声明的字段；密钥留空表示保留原值，勾选清除时发送 null。
function submit() {
  if (!canSave.value) return
  const configValues = {}
  for (const field of fieldsFor(form.notificationPluginId)) {
    const value = form.configValues[field.key]
    if (field.secret) {
      if (clearSecrets[field.key]) {
        configValues[field.key] = null
      } else if (typeof value === 'string' && value.trim() !== '') {
        configValues[field.key] = value
      }
      continue
    }
    if (value === null || value === undefined) continue
    if (typeof value === 'string' && value === '') continue
    configValues[field.key] = value
  }

  const payload = {
    name: form.name.trim(),
    configValues
  }
  if (props.mode === 'create') {
    payload.notificationPluginInstanceId = form.notificationPluginInstanceId.trim()
    payload.notificationPluginId = form.notificationPluginId
  }
  emit('submit', payload)
}
</script>
