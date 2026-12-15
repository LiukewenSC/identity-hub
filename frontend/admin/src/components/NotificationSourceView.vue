<template>
  <div>
    <div v-if="error" class="admin-error">{{ error }}</div>
    <div v-for="warning in defaultWarnings" :key="warning" class="admin-warning">{{ warning }}</div>

    <div class="admin-toolbar">
      <button class="admin-btn admin-btn-outline" :disabled="loading" @click="loadAll">刷新</button>
    </div>

    <div v-if="loading" class="admin-empty">加载中…</div>
    <div v-else-if="groups.length === 0" class="admin-empty">没有已加载的通知插件。</div>
    <template v-else>
      <section v-for="group in groups" :key="group.plugin.notificationPluginId" class="admin-card admin-notification-card">
        <div class="admin-card-header admin-group-header">
          <div>
            <div class="admin-group-title">
              <h3>{{ group.plugin.displayName }}</h3>
              <span class="admin-sub">{{ group.plugin.notificationPluginId }}</span>
              <span class="admin-sub">{{ capabilityLabel(group.plugin) }}</span>
              <span v-if="group.isUserDefault" class="admin-badge admin-badge-default">用户通知默认</span>
              <span v-if="group.isSystemDefault" class="admin-badge admin-badge-default">
                系统通知默认<span v-if="settings.defaultSystemNotificationRecipient"> · {{ settings.defaultSystemNotificationRecipient }}</span>
              </span>
              <span v-if="group.userDefaultUnavailable" class="admin-warning-inline">
                用户通知默认源没有启用配置
              </span>
              <span v-if="group.systemDefaultUnavailable" class="admin-warning-inline">
                系统通知默认源没有启用配置
              </span>
              <span v-if="group.plugin.schemaStatus !== 'OK'" class="admin-warning-inline">插件配置不可用</span>
            </div>
            <p class="admin-sub">
              当前使用：{{ group.enabledSource ? group.enabledSource.name : '未启用任何配置' }}
            </p>
          </div>
          <div class="admin-group-actions">
            <template v-if="supportsUser(group.plugin) && hasOperation('notification-source', 'default-update')">
              <button v-if="group.isUserDefault" class="admin-btn admin-btn-small" @click="clearUserDefault">
                取消用户默认
              </button>
              <button
                v-else
                class="admin-btn admin-btn-small"
                :disabled="!group.enabledSource"
                @click="setUserDefault(group.plugin.notificationPluginId)"
              >
                设为用户默认
              </button>
            </template>
            <template v-if="supportsSystem(group.plugin) && hasOperation('notification-source', 'default-update')">
              <button v-if="group.isSystemDefault" class="admin-btn admin-btn-small" @click="clearSystemDefault">
                取消系统默认
              </button>
              <button
                v-else
                class="admin-btn admin-btn-small"
                :disabled="!group.enabledSource"
                @click="openSystemDefault(group)"
              >
                设为系统默认
              </button>
            </template>
            <button
              class="admin-btn admin-btn-small admin-btn-primary"
              v-if="hasOperation('notification-source', 'create')" :disabled="group.plugin.schemaStatus !== 'OK'"
              @click="openCreate(group.plugin.notificationPluginId)"
            >
              新建配置
            </button>
          </div>
        </div>

        <div class="admin-card-body">
          <div v-if="group.sources.length === 0" class="admin-hint">该插件还没有配置。</div>
          <el-table v-else :data="group.sources" row-key="notificationPluginInstanceId">
            <el-table-column label="名称" min-width="220">
              <template #default="{ row }">
                <div class="admin-primary-cell">
                  <span class="admin-primary-text">{{ row.name }}</span>
                  <span class="admin-secondary-text">{{ row.notificationPluginInstanceId }}</span>
                </div>
              </template>
            </el-table-column>

            <el-table-column label="状态" width="120">
              <template #default="{ row }">
                <el-tag :type="row.enabled ? 'success' : 'info'" round>
                  {{ row.enabled ? '当前使用' : '未启用' }}
                </el-tag>
              </template>
            </el-table-column>

            <el-table-column label="启用" width="160">
              <template #default="{ row }">
                <el-switch
                  :model-value="row.enabled"
                  :disabled="(!row.enabled && !!group.enabledSource) || !hasOperation('notification-source', 'enable')"
                  @change="toggle(row, group, $event)"
                />
                <div v-if="!row.enabled && group.enabledSource" class="admin-hint">
                  请先停用当前配置
                </div>
              </template>
            </el-table-column>

            <el-table-column label="操作" width="180" fixed="right" align="right">
              <template #default="{ row }">
                <div class="admin-actions">
                  <el-button v-if="hasOperation('notification-source', 'update')" link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
                  <el-button v-if="hasOperation('notification-source', 'test')" link size="small" @click="openTest(row)">测试</el-button>
                  <el-button v-if="hasOperation('notification-source', 'delete')" link type="danger" size="small" @click="remove(row)">删除</el-button>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </section>
    </template>

    <el-drawer
      v-model="formVisible"
      :title="mode === 'create' ? '新建通知源' : '编辑通知源'"
      size="720px"
      destroy-on-close
      @closed="closeForm"
    >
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
    </el-drawer>

    <el-dialog
      v-model="systemDefaultVisible"
      :title="`设置系统通知默认：${systemDefaultPlugin?.displayName || ''}`"
      width="460px"
      destroy-on-close
      @closed="closeSystemDefault"
    >
      <el-form class="admin-form" @submit.prevent="submitSystemDefault">
        <div v-if="systemDefaultError" class="admin-error">{{ systemDefaultError }}</div>
        <div class="admin-field">
          <label for="system-default-recipient">系统通知收件人 <span class="admin-required">*</span></label>
          <input
            id="system-default-recipient"
            v-model="systemDefaultRecipient"
            type="text"
            placeholder="admin@example.com"
          />
          <p class="admin-hint">该收件人只用于系统通知，不会改变用户通知的收件人。</p>
        </div>
        <div class="admin-form-actions">
          <button type="button" class="admin-btn admin-btn-outline" @click="closeSystemDefault">取消</button>
          <button type="submit" class="admin-btn admin-btn-primary" :disabled="systemDefaultSaving">
            {{ systemDefaultSaving ? '保存中…' : '保存' }}
          </button>
        </div>
      </el-form>
    </el-dialog>

    <el-dialog
      v-model="testVisible"
      :title="`测试发送：${testingSource?.name || ''}`"
      width="560px"
      destroy-on-close
      @closed="closeTest"
    >
      <el-form class="admin-form" @submit.prevent="submitTest">
        <div v-if="testError" class="admin-error">{{ testError }}</div>
        <div v-if="testResult" class="admin-warning">
          已发送：{{ testResult.notificationPluginId }} / {{ testResult.notificationPluginInstanceId }}
        </div>

        <div v-if="isDualCapabilityTest" class="admin-field">
          <label for="test-category">通知类别 <span class="admin-required">*</span></label>
          <select id="test-category" v-model="testForm.category" @change="onTestCategoryChange">
            <option :value="null" disabled>请选择</option>
            <option value="USER">用户通知</option>
            <option value="SYSTEM">系统通知</option>
          </select>
        </div>

        <div v-if="testRecipientVisible" class="admin-field">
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
          <input id="test-title" v-model="testForm.title" type="text" placeholder="系统通知通常需要标题；短信可留空" />
        </div>

        <div class="admin-field">
          <label for="test-content">正文 <span class="admin-required">*</span></label>
          <textarea id="test-content" v-model="testForm.content" placeholder="通知正文"></textarea>
        </div>

        <p class="admin-hint">测试发送不会启用实例，也不会改变默认通知源或系统收件人。</p>

        <div class="admin-form-actions">
          <button type="button" class="admin-btn admin-btn-outline" @click="closeTest">关闭</button>
          <button type="submit" class="admin-btn admin-btn-primary" :disabled="testing || !canTest">
            {{ testing ? '发送中…' : '发送' }}
          </button>
        </div>
      </el-form>
    </el-dialog>
  </div>
</template>

<script setup>
import { hasOperation } from '../permissions.js'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import NotificationSourceForm from './NotificationSourceForm.vue'
import {
  createNotificationSource,
  deleteNotificationSource,
  errorMessage,
  getNotificationSettings,
  getNotificationSource,
  listNotificationPlugins,
  listNotificationSources,
  setDefaultSystemNotificationPlugin,
  setDefaultUserNotificationPlugin,
  setNotificationSourceEnabled,
  testNotificationSource,
  updateNotificationSource
} from '../api.js'

const emit = defineEmits(['auth-error'])

const plugins = ref([])
const sources = ref([])
const settings = ref({
  defaultUserNotificationPluginId: null,
  defaultSystemNotificationPluginId: null,
  defaultSystemNotificationRecipient: null
})
const loading = ref(false)
const error = ref('')

const formVisible = ref(false)
const mode = ref('create')
const editingSource = ref(null)
const presetPluginId = ref('')
const saving = ref(false)
const formError = ref('')

const systemDefaultVisible = ref(false)
const systemDefaultPlugin = ref(null)
const systemDefaultRecipient = ref('')
const systemDefaultError = ref('')
const systemDefaultSaving = ref(false)

const testVisible = ref(false)
const testingSource = ref(null)
const testForm = reactive({ category: null, recipient: '', title: '', content: '' })
const testError = ref('')
const testResult = ref(null)
const testing = ref(false)

onMounted(() => {
  loadAll()
})

// 并行加载插件目录、通知源列表和两个默认设置；401/503 交给管理页壳处理。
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
    settings.value = settingsResponse.data.data || {
      defaultUserNotificationPluginId: null,
      defaultSystemNotificationPluginId: null,
      defaultSystemNotificationRecipient: null
    }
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
    const isUserDefault = settings.value.defaultUserNotificationPluginId === plugin.notificationPluginId
    const isSystemDefault = settings.value.defaultSystemNotificationPluginId === plugin.notificationPluginId
    return {
      plugin,
      sources: pluginSources,
      enabledSource,
      isUserDefault,
      isSystemDefault,
      userDefaultUnavailable: isUserDefault && !enabledSource,
      systemDefaultUnavailable: isSystemDefault && !enabledSource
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
          supportedCategories: [],
          requiresSystemRecipient: false,
          schemaStatus: 'MISSING',
          configSchema: null
        },
        sources: [],
        enabledSource: null,
        isUserDefault: false,
        isSystemDefault: false,
        userDefaultUnavailable: false,
        systemDefaultUnavailable: false
      }
      unknownGroups.push(group)
    }
    group.sources.push(source)
    if (source.enabled) group.enabledSource = source
  }
  return [...known, ...unknownGroups]
})

// 两个默认源可能未加载或没有启用配置，按类别分别给出警告。
const defaultWarnings = computed(() => {
  const warnings = []
  const userPluginId = settings.value.defaultUserNotificationPluginId
  if (userPluginId) {
    const group = groups.value.find((item) => item.plugin.notificationPluginId === userPluginId)
    if (!group) {
      warnings.push(`用户通知默认源 ${userPluginId} 的插件未加载，未指定插件的用户通知会失败。`)
    } else if (!group.enabledSource) {
      warnings.push(`用户通知默认源 ${userPluginId} 当前没有启用配置，未指定插件的用户通知会失败。`)
    }
  }
  const systemPluginId = settings.value.defaultSystemNotificationPluginId
  if (systemPluginId) {
    const group = groups.value.find((item) => item.plugin.notificationPluginId === systemPluginId)
    if (!group) {
      warnings.push(`系统通知默认源 ${systemPluginId} 的插件未加载，未指定插件的系统通知会失败。`)
    } else if (!group.enabledSource) {
      warnings.push(`系统通知默认源 ${systemPluginId} 当前没有启用配置，未指定插件的系统通知会失败。`)
    }
  }
  return warnings
})

function supportsUser(plugin) {
  return (plugin.supportedCategories || []).includes('USER')
}

function supportsSystem(plugin) {
  return (plugin.supportedCategories || []).includes('SYSTEM')
}

function capabilityLabel(plugin) {
  const categories = plugin.supportedCategories || []
  const user = categories.includes('USER')
  const system = categories.includes('SYSTEM')
  if (user && system) return '支持：用户通知 / 系统通知'
  if (user) return '支持：用户通知'
  if (system) return '支持：系统通知'
  return '支持：未知'
}

const testingPlugin = computed(() => {
  const source = testingSource.value
  if (!source) return null
  return plugins.value.find(
    (plugin) => plugin.notificationPluginId === source.notificationPluginId
  ) || null
})

const isDualCapabilityTest = computed(() => {
  return (testingPlugin.value?.supportedCategories || []).length > 1
})

const testRecipientVisible = computed(() => {
  if (testForm.category === 'USER') return true
  return testForm.category === 'SYSTEM' && !!testingPlugin.value?.requiresSystemRecipient
})

const recipientPlaceholder = computed(() => {
  return testForm.category === 'SYSTEM' ? 'admin@example.com' : 'user@example.com'
})

const recipientHint = computed(() => {
  if (testForm.category === 'SYSTEM') {
    return '系统通知收件人；测试时可以覆盖默认设置。'
  }
  return '用户通知收件人，由插件校验收件人格式。'
})

const canTest = computed(() => {
  if (!testForm.category || !testForm.content.trim()) return false
  if (testForm.category === 'USER') return !!testForm.recipient.trim()
  if (testForm.category === 'SYSTEM') {
    return testingPlugin.value?.requiresSystemRecipient ? !!testForm.recipient.trim() : true
  }
  return false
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
    ElMessage.success('通知源已保存')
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

async function setUserDefault(pluginId) {
  try {
    await setDefaultUserNotificationPlugin(pluginId)
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function clearUserDefault() {
  return setUserDefault(null)
}

// 系统默认需要收件人时弹窗配置；固定目的地渠道直接设置。
function openSystemDefault(group) {
  systemDefaultPlugin.value = group.plugin
  systemDefaultRecipient.value = settings.value.defaultSystemNotificationRecipient || ''
  systemDefaultError.value = ''
  if (group.plugin.requiresSystemRecipient) {
    systemDefaultVisible.value = true
  } else {
    saveSystemDefault(group.plugin.notificationPluginId, null)
  }
}

async function saveSystemDefault(pluginId, recipient) {
  try {
    await setDefaultSystemNotificationPlugin(pluginId, recipient)
    systemDefaultVisible.value = false
    systemDefaultError.value = ''
    await loadAll()
  } catch (requestError) {
    const status = requestError?.response?.status
    if (status === 401 || status === 503) {
      systemDefaultVisible.value = false
      handleApiError(requestError)
      return
    }
    const message = errorMessage(requestError)
    systemDefaultError.value = message
    error.value = message
  }
}

async function clearSystemDefault() {
  await saveSystemDefault(null, null)
}

function closeSystemDefault() {
  systemDefaultVisible.value = false
  systemDefaultPlugin.value = null
  systemDefaultRecipient.value = ''
  systemDefaultError.value = ''
}

async function submitSystemDefault() {
  const plugin = systemDefaultPlugin.value
  if (!plugin) return
  const recipient = systemDefaultRecipient.value.trim()
  if (plugin.requiresSystemRecipient && !recipient) {
    systemDefaultError.value = '请输入系统通知收件人'
    return
  }
  systemDefaultSaving.value = true
  systemDefaultError.value = ''
  try {
    await saveSystemDefault(plugin.notificationPluginId, recipient || null)
  } finally {
    systemDefaultSaving.value = false
  }
}

async function remove(source) {
  try {
    await ElMessageBox.confirm(
      `删除通知源“${source.name}”？该操作不可恢复。`,
      '删除通知源',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  try {
    await deleteNotificationSource(source.notificationPluginInstanceId)
    ElMessage.success('通知源已删除')
    await loadAll()
  } catch (requestError) {
    handleApiError(requestError)
  }
}

function openTest(source) {
  testingSource.value = source
  const plugin = plugins.value.find(
    (item) => item.notificationPluginId === source.notificationPluginId
  )
  const categories = plugin?.supportedCategories || []
  testForm.category = categories.length === 1 ? categories[0] : null
  testForm.recipient = ''
  testForm.title = ''
  testForm.content = ''
  if (testForm.category === 'SYSTEM' && plugin?.requiresSystemRecipient) {
    testForm.recipient = settings.value.defaultSystemNotificationRecipient || ''
  }
  testError.value = ''
  testResult.value = null
  testVisible.value = true
}

function onTestCategoryChange() {
  if (testForm.category === 'SYSTEM' && testingPlugin.value?.requiresSystemRecipient) {
    testForm.recipient = settings.value.defaultSystemNotificationRecipient || ''
  } else {
    testForm.recipient = ''
  }
}

function closeTest() {
  testVisible.value = false
  testingSource.value = null
  testError.value = ''
  testResult.value = null
}

// 测试发送不改变启用状态、默认设置或系统收件人，只验证当前实例配置。
async function submitTest() {
  if (!canTest.value) return
  testing.value = true
  testError.value = ''
  testResult.value = null
  try {
    const recipient = testForm.category === 'SYSTEM'
      && !testingPlugin.value?.requiresSystemRecipient
      ? null
      : testForm.recipient.trim()
    const response = await testNotificationSource(testingSource.value.notificationPluginInstanceId, {
      category: testForm.category,
      recipient,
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
