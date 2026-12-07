<template>
  <div>
    <div v-if="error" class="admin-error">{{ error }}</div>
    <div v-if="defaultWarning" class="admin-warning">{{ defaultWarning }}</div>

    <div class="admin-toolbar">
      <button class="admin-btn admin-btn-outline" :disabled="loading" @click="loadAll">刷新</button>
    </div>

    <div v-if="loading" class="admin-empty">加载中…</div>
    <div v-else-if="groups.length === 0" class="admin-empty">没有已加载的通知插件。</div>
    <template v-else>
      <section v-for="group in groups" :key="group.plugin.notificationPluginId" class="admin-section">
        <div class="admin-group-header">
          <div>
            <div class="admin-group-title">
              <h3>{{ group.plugin.displayName }}</h3>
              <span class="admin-sub">{{ group.plugin.notificationPluginId }}</span>
              <span v-if="group.isDefault" class="admin-badge admin-badge-default">默认通知源</span>
              <span v-if="group.defaultUnavailable" class="admin-warning-inline">
                默认通知源没有启用配置
              </span>
              <span v-if="group.plugin.schemaStatus !== 'OK'" class="admin-warning-inline">插件配置不可用</span>
            </div>
            <p class="admin-sub">
              当前使用：{{ group.enabledSource ? group.enabledSource.name : '未启用任何配置' }}
            </p>
          </div>
          <div class="admin-group-actions">
            <button v-if="group.isDefault" class="admin-btn admin-btn-small" @click="clearDefault">
              取消默认
            </button>
            <button
              v-else
              class="admin-btn admin-btn-small"
              :disabled="!group.enabledSource"
              @click="setDefault(group.plugin.notificationPluginId)"
            >
              设为默认
            </button>
            <button
              class="admin-btn admin-btn-small admin-btn-primary"
              :disabled="group.plugin.schemaStatus !== 'OK'"
              @click="openCreate(group.plugin.notificationPluginId)"
            >
              新建配置
            </button>
          </div>
        </div>

        <div v-if="group.sources.length === 0" class="admin-hint">该插件还没有配置。</div>
        <div v-else class="admin-table-wrap">
          <table class="admin-table">
            <thead>
              <tr>
                <th>名称</th>
                <th>状态</th>
                <th>启用</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="source in group.sources" :key="source.notificationPluginInstanceId">
                <td>
                  <strong>{{ source.name }}</strong>
                  <div class="admin-sub">{{ source.notificationPluginInstanceId }}</div>
                </td>
                <td>
                  <span :class="['admin-badge', source.enabled ? 'admin-badge-on' : 'admin-badge-off']">
                    {{ source.enabled ? '当前使用' : '未启用' }}
                  </span>
                </td>
                <td>
                  <label class="admin-checkbox">
                    <input
                      type="checkbox"
                      :checked="source.enabled"
                      :disabled="!source.enabled && !!group.enabledSource"
                      @change="toggle(source, group, $event.target.checked)"
                    />
                    <span>{{ source.enabled ? '停用' : '启用' }}</span>
                  </label>
                  <div v-if="!source.enabled && group.enabledSource" class="admin-hint">
                    请先停用当前配置
                  </div>
                </td>
                <td class="admin-actions">
                  <button class="admin-btn admin-btn-small" @click="openEdit(source)">编辑</button>
                  <button class="admin-btn admin-btn-small" @click="openTest(source)">测试</button>
                  <button class="admin-btn admin-btn-small admin-btn-danger" @click="remove(source)">
                    删除
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>

    <div v-if="formVisible" class="admin-modal-backdrop" @click.self="closeForm">
      <div class="admin-modal">
        <div class="admin-modal-header">
          <h2>{{ mode === 'create' ? '新建通知源' : '编辑通知源' }}</h2>
          <button class="admin-close" type="button" @click="closeForm">×</button>
        </div>
        <NotificationSourceForm
          :plugins="plugins"
          :source="editingSource"
          :mode="mode"
          :preset-plugin-id="presetPluginId"
          :saving="saving"
          :error="formError"
          @submit="save"
          @cancel="closeForm"
        />
      </div>
    </div>

    <div v-if="testVisible" class="admin-modal-backdrop" @click.self="closeTest">
      <div class="admin-modal">
        <div class="admin-modal-header">
          <h2>测试发送：{{ testingSource?.name }}</h2>
          <button class="admin-close" type="button" @click="closeTest">×</button>
        </div>
        <form class="admin-form" @submit.prevent="submitTest">
          <div v-if="testError" class="admin-error">{{ testError }}</div>
          <div v-if="testResult" class="admin-warning">
            已发送：{{ testResult.notificationPluginId }} / {{ testResult.notificationPluginInstanceId }}
          </div>

          <div class="admin-field">
            <label for="test-recipient">收件人 <span class="admin-required">*</span></label>
            <input
              id="test-recipient"
              v-model="testForm.recipient"
              type="text"
              :placeholder="recipientPlaceholder"
            />
            <p class="admin-hint">{{ recipientHint }}</p>
          </div>

          <div class="admin-field">
            <label for="test-title">标题</label>
            <input id="test-title" v-model="testForm.title" type="text" placeholder="邮件主题；短信可留空" />
          </div>

          <div class="admin-field">
            <label for="test-content">正文 <span class="admin-required">*</span></label>
            <textarea id="test-content" v-model="testForm.content" placeholder="通知正文"></textarea>
          </div>

          <p class="admin-hint">测试发送不会启用实例，也不会改变默认通知源。</p>

          <div class="admin-form-actions">
            <button type="button" class="admin-btn admin-btn-outline" @click="closeTest">关闭</button>
            <button type="submit" class="admin-btn admin-btn-primary" :disabled="testing || !canTest">
              {{ testing ? '发送中…' : '发送' }}
            </button>
          </div>
        </form>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import NotificationSourceForm from './NotificationSourceForm.vue'
import {
  createNotificationSource,
  deleteNotificationSource,
  errorMessage,
  getNotificationSettings,
  getNotificationSource,
  listNotificationPlugins,
  listNotificationSources,
  setDefaultNotificationPlugin,
  setNotificationSourceEnabled,
  testNotificationSource,
  updateNotificationSource
} from '../api.js'

const emit = defineEmits(['auth-error'])

const plugins = ref([])
const sources = ref([])
const settings = ref({ defaultNotificationPluginId: null })
const loading = ref(false)
const error = ref('')

const formVisible = ref(false)
const mode = ref('create')
const editingSource = ref(null)
const presetPluginId = ref('')
const saving = ref(false)
const formError = ref('')

const testVisible = ref(false)
const testingSource = ref(null)
const testForm = reactive({ recipient: '', title: '', content: '' })
const testError = ref('')
const testResult = ref(null)
const testing = ref(false)

onMounted(() => {
  loadAll()
})

// 并行加载插件目录、通知源列表和默认设置；401/503 交给管理页壳处理。
async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    const [pluginResponse, sourceResponse, settingsResponse] = await Promise.all([
      listNotificationPlugins(),
      listNotificationSources(),
      getNotificationSettings()
    ])
    plugins.value = pluginResponse.data.data || []
    sources.value = sourceResponse.data.data || []
    settings.value = settingsResponse.data.data || { defaultNotificationPluginId: null }
  } catch (requestError) {
    handleApiError(requestError)
  } finally {
    loading.value = false
  }
}

// 按插件分组；未加载插件的遗留实例单独成组，避免数据消失。
const groups = computed(() => {
  const known = plugins.value.map((plugin) => {
    const pluginSources = sources.value.filter(
      (source) => source.notificationPluginId === plugin.notificationPluginId
    )
    const enabledSource = pluginSources.find((source) => source.enabled) || null
    const isDefault = settings.value.defaultNotificationPluginId === plugin.notificationPluginId
    return {
      plugin,
      sources: pluginSources,
      enabledSource,
      isDefault,
      defaultUnavailable: isDefault && !enabledSource
    }
  })

  const knownIds = new Set(plugins.value.map((plugin) => plugin.notificationPluginId))
  const unknownGroups = []
  for (const source of sources.value) {
    if (knownIds.has(source.notificationPluginId)) continue
    let group = unknownGroups.find(
      (item) => item.plugin.notificationPluginId === source.notificationPluginId
    )
    if (!group) {
      group = {
        plugin: {
          notificationPluginId: source.notificationPluginId,
          displayName: source.pluginDisplayName || source.notificationPluginId,
          schemaStatus: 'MISSING',
          configSchema: null
        },
        sources: [],
        enabledSource: null,
        isDefault: false,
        defaultUnavailable: false
      }
      unknownGroups.push(group)
    }
    group.sources.push(source)
    if (source.enabled) group.enabledSource = source
  }
  return [...known, ...unknownGroups]
})

// 默认插件可能未加载或没有启用配置，页面顶部给出统一警告。
const defaultWarning = computed(() => {
  const pluginId = settings.value.defaultNotificationPluginId
  if (!pluginId) return ''
  const group = groups.value.find((item) => item.plugin.notificationPluginId === pluginId)
  if (!group) return `默认通知源 ${pluginId} 的插件未加载，未指定插件的通知会失败。`
  if (!group.enabledSource) return `默认通知源 ${pluginId} 当前没有启用配置，未指定插件的通知会失败。`
  return ''
})

const recipientPlaceholder = computed(() => {
  return testingSource.value?.notificationPluginId === 'system_notify_sms'
    ? '13800000000'
    : 'user@example.com'
})

const recipientHint = computed(() => {
  return testingSource.value?.notificationPluginId === 'system_notify_sms'
    ? '短信收件人，支持 +86 前缀和空格。'
    : '邮件收件人邮箱地址。'
})

const canTest = computed(() => {
  return !!testForm.recipient.trim() && !!testForm.content.trim()
})

// 401 清空令牌并回到令牌门禁；503 回到禁用提示；其余错误留在本视图。
function handleApiError(requestError) {
  const status = requestError?.response?.status
  if (status === 401 || status === 503) {
    emit('auth-error', requestError)
    return true
  }
  error.value = errorMessage(requestError)
  return false
}

function openCreate(pluginId) {
  mode.value = 'create'
  editingSource.value = null
  presetPluginId.value = pluginId
  formError.value = ''
  formVisible.value = true
}

// 编辑前先取详情，避免列表摘要缺少 configValues/secretStates。
async function openEdit(source) {
  formError.value = ''
  try {
    const response = await getNotificationSource(source.notificationPluginInstanceId)
    editingSource.value = response.data.data
    presetPluginId.value = ''
    mode.value = 'edit'
    formVisible.value = true
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function closeForm() {
  formVisible.value = false
  editingSource.value = null
  presetPluginId.value = ''
  formError.value = ''
}

// 创建走 POST，修改走 PUT；保存成功后关闭弹窗并刷新列表。
async function save(payload) {
  saving.value = true
  formError.value = ''
  try {
    if (mode.value === 'create') {
      await createNotificationSource(payload)
    } else {
      await updateNotificationSource(editingSource.value.notificationPluginInstanceId, payload)
    }
    closeForm()
    await loadAll()
  } catch (requestError) {
    if (requestError?.response?.status === 401 || requestError?.response?.status === 503) {
      closeForm()
      handleApiError(requestError)
      return
    }
    formError.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

// 启用前先在列表层判定：同组已有启用实例时直接提示，后端仍会独立校验。
async function toggle(source, group, checked) {
  if (checked && group.enabledSource
      && group.enabledSource.notificationPluginInstanceId !== source.notificationPluginInstanceId) {
    error.value = '请先停用当前配置'
    return
  }
  try {
    await setNotificationSourceEnabled(source.notificationPluginInstanceId, checked)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function setDefault(pluginId) {
  try {
    await setDefaultNotificationPlugin(pluginId)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function clearDefault() {
  try {
    await setDefaultNotificationPlugin(null)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

async function remove(source) {
  if (!window.confirm(`删除通知源“${source.name}”？该操作不可恢复。`)) return
  try {
    await deleteNotificationSource(source.notificationPluginInstanceId)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function openTest(source) {
  testingSource.value = source
  testForm.recipient = ''
  testForm.title = ''
  testForm.content = ''
  testError.value = ''
  testResult.value = null
  testVisible.value = true
}

function closeTest() {
  testVisible.value = false
  testingSource.value = null
  testError.value = ''
  testResult.value = null
}

// 测试发送不改变启用状态或默认设置，只验证当前实例配置。
async function submitTest() {
  if (!canTest.value) return
  testing.value = true
  testError.value = ''
  testResult.value = null
  try {
    const response = await testNotificationSource(testingSource.value.notificationPluginInstanceId, {
      recipient: testForm.recipient.trim(),
      title: testForm.title.trim() || null,
      content: testForm.content
    })
    testResult.value = response.data.data
  } catch (requestError) {
    if (requestError?.response?.status === 401 || requestError?.response?.status === 503) {
      closeTest()
      handleApiError(requestError)
      return
    }
    testError.value = errorMessage(requestError)
  } finally {
    testing.value = false
  }
}
</script>
