<template>
  <el-form class="admin-form" @submit.prevent="submit">
    <div v-if="error" class="admin-error">{{ error }}</div>

    <section class="admin-section">
      <h3>基础信息</h3>

      <div class="admin-field">
        <label for="application-instance-id">实例 ID <span class="admin-required">*</span></label>
        <input
          id="application-instance-id"
          v-model="form.applicationPluginInstanceId"
          type="text"
          :readonly="mode === 'edit'"
          placeholder="例如 corp-oidc"
        />
        <p class="admin-hint">宿主业务标识，创建后不可修改。</p>
      </div>

      <div class="admin-field">
        <label for="application-plugin">插件 <span class="admin-required">*</span></label>
        <select
          v-if="mode === 'create'"
          id="application-plugin"
          :value="form.applicationPluginId"
          @change="onPluginChange"
        >
          <option value="">请选择插件</option>
          <option v-for="plugin in plugins" :key="plugin.applicationPluginId" :value="plugin.applicationPluginId">
            {{ plugin.displayName }} ({{ plugin.applicationPluginId }})
            <template v-if="plugin.schemaStatus !== 'OK'"> · 配置描述不可用</template>
          </option>
        </select>
        <input v-else id="application-plugin" type="text" :value="form.applicationPluginId" readonly />
        <p v-if="mode === 'edit'" class="admin-hint">插件类型创建后不可修改。</p>
      </div>

      <div class="admin-field">
        <label for="application-instance-key">应用标识 <span class="admin-required">*</span></label>
        <input
          id="application-instance-key"
          v-model="form.applicationPluginInstanceKey"
          type="text"
          :readonly="mode === 'edit'"
          placeholder="例如 demo_app 或 identity-hub-oidc-demo"
        />
        <p class="admin-hint">
          OAuth2/OIDC 填 client_id，SAML 填 entityID；同一插件内唯一，创建后不可修改。
        </p>
      </div>

      <div class="admin-field">
        <label for="application-name">名称 <span class="admin-required">*</span></label>
        <input id="application-name" v-model="form.name" type="text" placeholder="例如 企业 OIDC 应用" />
      </div>

      <div class="admin-field">
        <label>图标</label>
        <template v-if="mode === 'edit'">
          <div class="app-icon-row">
            <img
              v-if="!iconPreviewFailed"
              :key="iconFileId || 'default'"
              :src="applicationIconUrl({ applicationPluginInstanceId: form.applicationPluginInstanceId, iconFileId })"
              alt="应用图标"
              class="app-icon-img"
              @error="iconPreviewFailed = true"
            />
            <el-upload
              v-if="hasOperation('application-instance', 'update')"
              :http-request="handleIconUpload"
              :before-upload="beforeIconUpload"
              accept="image/png,image/jpeg,image/webp"
              :show-file-list="false"
            >
              <el-button :loading="iconUploading">上传图标</el-button>
            </el-upload>
            <el-button v-if="iconFileId && hasOperation('application-instance', 'update')" text type="danger" :loading="iconUploading" @click="clearIcon">
              清除图标
            </el-button>
          </div>
          <p class="admin-hint">在用户门户应用列表中展示；未上传自定义图标时展示插件默认图；支持 PNG / JPEG / WebP，不超过 5 MiB。</p>
        </template>
        <p v-else class="admin-hint">创建并保存后可上传图标。</p>
      </div>

      <label v-if="mode === 'create'" class="admin-checkbox">
        <input v-model="form.enabled" type="checkbox" />
        <span>创建后启用</span>
      </label>

      <!-- 第二步开关是宿主登录策略而非插件配置，放在基础信息区并随 payload 顶层字段提交 -->
      <label class="admin-checkbox">
        <input v-model="form.requireSecondAuth" type="checkbox" />
        <span>要求第二步认证（敏感应用建议开启）</span>
      </label>
      <p class="admin-hint">
        开启后用户完成第一步认证还须通过第二步验证方式；已登录会话访问该应用时会要求补完第二步。
      </p>

    </section>

    <section class="admin-section">
      <h3>插件配置</h3>

      <div v-if="!selectedPlugin" class="admin-hint">请选择插件。</div>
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
      <button v-if="hasOperation('application-instance', mode === 'create' ? 'create' : 'update')" type="submit" class="admin-btn admin-btn-primary" :disabled="saving || !canSave">
        {{ saving ? '保存中…' : '保存' }}
      </button>
    </div>
  </el-form>
</template>

<script setup>
import { hasOperation } from '../permissions.js'
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import DynamicField from './DynamicField.vue'
import {
  applicationIconUrl,
  clearApplicationIcon,
  errorMessage,
  uploadApplicationIcon
} from '../api.js'

const props = defineProps({
  plugins: { type: Array, default: () => [] },
  instance: { type: Object, default: null },
  mode: { type: String, default: 'create' },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['submit', 'cancel', 'icon-changed'])

const iconFileId = ref(null)
const iconUploading = ref(false)
const iconPreviewFailed = ref(false)

const form = reactive({
  applicationPluginInstanceId: '',
  applicationPluginId: '',
  applicationPluginInstanceKey: '',
  name: '',
  enabled: true,
  requireSecondAuth: false,
  configValues: {}
})

// 记录每个可选密钥字段是否被显式清除；勾选后提交 null，而不是省略字段。
const clearSecrets = reactive({})

const selectedPlugin = computed(() => {
  return props.plugins.find((plugin) => plugin.applicationPluginId === form.applicationPluginId) || null
})

const schemaAvailable = computed(() => {
  return selectedPlugin.value?.schemaStatus === 'OK' && !!selectedPlugin.value.configSchema
})

const secretStates = computed(() => props.instance?.secretStates || {})

// 只有可选且已经配置的密钥才展示清除入口；必填密钥仍由后端拒绝清除。
function canClearSecret(field) {
  return field.secret && !field.required && !!secretStates.value[field.key]
}

const canSave = computed(() => {
  if (!form.name.trim()
      || !form.applicationPluginInstanceId.trim()
      || !form.applicationPluginInstanceKey.trim()) return false
  if (props.mode === 'create' && !selectedPlugin.value) return false
  if (props.mode === 'create' && !schemaAvailable.value) return false
  return true
})

watch(
  () => [props.mode, props.instance, props.plugins],
  () => initialize(),
  { immediate: true, deep: true }
)

// 表单初始化：编辑模式用详情回填；创建模式选第一个 schema 可用的插件。
// 密钥字段始终从空字符串开始，只显示“已配置”提示，不把密钥写进表单值。
function initialize() {
  if (props.mode === 'edit' && props.instance) {
    form.applicationPluginInstanceId = props.instance.applicationPluginInstanceId
    form.applicationPluginId = props.instance.applicationPluginId
    form.applicationPluginInstanceKey = props.instance.applicationPluginInstanceKey
    form.name = props.instance.name
    form.enabled = props.instance.enabled
    form.requireSecondAuth = !!props.instance.requireSecondAuth
    iconFileId.value = props.instance.iconFileId || null
    iconPreviewFailed.value = false
    resetConfig(props.instance.configValues || {}, props.instance.applicationPluginId)
    return
  }
  iconFileId.value = null
  iconPreviewFailed.value = false

  const firstPlugin = props.plugins.find((plugin) => plugin.schemaStatus === 'OK') || props.plugins[0] || null
  form.applicationPluginInstanceId = ''
  form.applicationPluginId = firstPlugin?.applicationPluginId || ''
  form.applicationPluginInstanceKey = ''
  form.name = ''
  form.enabled = true
  form.requireSecondAuth = false
  resetConfig({}, form.applicationPluginId)
}

// 按插件 schema 重置 configValues：密钥占位为空，布尔无默认值时保持未设置，列表默认空数组。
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
  const plugin = props.plugins.find((item) => item.applicationPluginId === pluginId)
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

function beforeIconUpload(file) {
  const allowed = ['image/png', 'image/jpeg', 'image/webp']
  if (!allowed.includes(file.type)) {
    ElMessage.error('仅支持 PNG、JPEG、WebP 图片。')
    return false
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图标大小不能超过 5 MiB。')
    return false
  }
  return true
}

async function handleIconUpload(options) {
  iconUploading.value = true
  try {
    const response = await uploadApplicationIcon(form.applicationPluginInstanceId, options.file)
    iconFileId.value = response.data?.data?.iconFileId || null
    iconPreviewFailed.value = false
    ElMessage.success('图标已更新。')
    emit('icon-changed')
    options.onSuccess()
  } catch (requestError) {
    ElMessage.error(errorMessage(requestError))
    options.onError(requestError)
  } finally {
    iconUploading.value = false
  }
}

async function clearIcon() {
  iconUploading.value = true
  try {
    await clearApplicationIcon(form.applicationPluginInstanceId)
    iconFileId.value = null
    iconPreviewFailed.value = false
    ElMessage.success('图标已清除。')
    emit('icon-changed')
  } catch (requestError) {
    ElMessage.error(errorMessage(requestError))
  } finally {
    iconUploading.value = false
  }
}

// 创建时切换插件会重置插件配置区；编辑模式插件下拉框只读。
function onPluginChange(event) {
  form.applicationPluginId = event.target.value
  resetConfig({}, form.applicationPluginId)
}

// 提交时只发送 schema 声明的字段：
// - 非密钥字段空字符串或未设置跳过，空数组/0/false 保留；
// - 密钥字段只在用户输入新值或显式清除时发送，留空表示后端保留原值。
function submit() {
  if (!canSave.value) return
  const configValues = {}
  for (const field of fieldsFor(form.applicationPluginId)) {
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
    configValues,
    // 顶层宿主字段：不能塞进 configValues，后者只承载 schema 声明的插件私有配置。
    requireSecondAuth: form.requireSecondAuth
  }
  if (props.mode === 'create') {
    payload.applicationPluginInstanceId = form.applicationPluginInstanceId.trim()
    payload.applicationPluginId = form.applicationPluginId
    payload.applicationPluginInstanceKey = form.applicationPluginInstanceKey.trim()
    payload.enabled = form.enabled
  }
  emit('submit', payload)
}
</script>

<style scoped>
.app-icon-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.app-icon-img {
  width: 48px;
  height: 48px;
  border-radius: 8px;
  object-fit: contain;
}
</style>
