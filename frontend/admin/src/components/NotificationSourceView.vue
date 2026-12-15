<template>
  <div>
    <AdminPageHeader
      title="通知源"
      description="管理邮件、短信通知源，以及用户通知和系统通知的默认配置。"
    >
      <template #actions>
        <el-button :loading="loading" @click="loadAll">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
        <el-button v-if="hasOperation('notification-source', 'create')" type="primary" @click="openCreate()">
          <el-icon><Plus /></el-icon>
          <span>新建配置</span>
        </el-button>
      </template>
    </AdminPageHeader>

    <el-alert
      v-if="error"
      class="admin-page-alert"
      :title="error"
      type="error"
      :closable="false"
      show-icon
    />
    <el-alert
      v-for="warning in defaultWarnings"
      :key="warning"
      class="admin-page-alert"
      :title="warning"
      type="warning"
      :closable="false"
      show-icon
    />

    <div v-if="loading" class="admin-card admin-card-body admin-empty">加载中…</div>
    <div v-else-if="groups.length === 0" class="admin-card admin-card-body">
      <EmptyState title="没有已加载的通知插件" description="通知插件加载后会在此按插件分组展示配置。" />
    </div>
    <template v-else>
      <div class="notification-summary">
        <div v-for="item in summaryItems" :key="item.label" class="admin-card notification-summary-item">
          <el-icon v-if="item.warning" style="color: var(--admin-warning)"><WarningFilled /></el-icon>
          <el-icon v-else style="color: var(--admin-success)"><CircleCheckFilled /></el-icon>
          <div>
            <div class="notification-summary-label">{{ item.label }}</div>
            <div class="notification-summary-value">{{ item.text }}</div>
          </div>
        </div>
      </div>

      <div class="notification-plugin-grid">
        <section
          v-for="group in groups"
          :key="group.plugin.notificationPluginId"
          class="admin-card notification-plugin-card"
        >
          <div class="admin-card-head">
            <div>
              <h3 class="admin-card-title">{{ group.plugin.displayName }}</h3>
              <div class="admin-card-meta">
                <code class="org-detail-code">{{ group.plugin.notificationPluginId }}</code>
                <el-tag
                  v-for="category in capabilityTags(group.plugin)"
                  :key="category"
                  size="small"
                  effect="plain"
                >
                  {{ category }}
                </el-tag>
                <span v-if="group.plugin.schemaStatus !== 'OK'" class="admin-warning-inline">插件配置不可用</span>
              </div>
            </div>
          </div>

          <div v-if="group.sources.length === 0" class="admin-card-body admin-empty" style="padding: 24px 18px">
            尚未配置
          </div>
          <div v-else class="notification-config-list">
            <div v-for="row in group.sources" :key="row.notificationPluginInstanceId" class="notification-config-row">
              <button type="button" class="notification-config-main" @click="openDetail(row)">
                <span class="admin-primary-cell">
                  <span class="admin-primary-text">{{ row.name }}</span>
                  <span class="admin-secondary-text">{{ row.notificationPluginInstanceId }}</span>
                  <span v-if="!row.enabled && group.enabledSource" class="admin-hint">请先停用当前配置</span>
                </span>
              </button>
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small" round>
                {{ row.enabled ? '当前使用' : '未启用' }}
              </el-tag>
              <el-switch
                :model-value="row.enabled"
                :disabled="(!row.enabled && !!group.enabledSource) || !hasOperation('notification-source', 'enable')"
                @change="toggle(row, group, $event)"
              />
              <el-button v-if="hasOperation('notification-source', 'test')" link size="small" @click="openTest(row)">测试</el-button>
              <el-dropdown trigger="click" @command="(command) => handleRowCommand(command, row)">
                <el-button link size="small">
                  更多
                  <el-icon><ArrowDown /></el-icon>
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="detail">进入配置</el-dropdown-item>
                    <el-dropdown-item v-if="hasOperation('notification-source', 'delete')" command="delete" divided>删除</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </div>

          <div class="notification-plugin-foot">
            <template v-if="supportsUser(group.plugin) && hasOperation('notification-source', 'default-update')">
              <el-button v-if="group.isUserDefault" size="small" @click="clearUserDefault">取消用户默认</el-button>
              <el-button
                v-else
                size="small"
                :disabled="!group.enabledSource"
                @click="setUserDefault(group.plugin.notificationPluginId)"
              >
                设为用户默认
              </el-button>
            </template>
            <template v-if="supportsSystem(group.plugin) && hasOperation('notification-source', 'default-update')">
              <el-button v-if="group.isSystemDefault" size="small" @click="clearSystemDefault">取消系统默认</el-button>
              <el-button
                v-else
                size="small"
                :disabled="!group.enabledSource"
                @click="openSystemDefault(group)"
              >
                设为系统默认
              </el-button>
            </template>
            <span style="flex: 1" />
            <el-button
              type="primary"
              size="small"
              v-if="hasOperation('notification-source', 'create')" :disabled="group.plugin.schemaStatus !== 'OK'"
              @click="openCreate(group.plugin.notificationPluginId)"
            >
              新建配置
            </el-button>
          </div>
        </section>
      </div>
    </template>

    <el-dialog
      v-model="systemDefaultVisible"
      :title="`设置系统通知默认：${systemDefaultPlugin?.displayName || ''}`"
      width="460px"
      destroy-on-close
      @closed="closeSystemDefault"
    >
      <el-alert
        v-if="systemDefaultError"
        class="admin-page-alert"
        :title="systemDefaultError"
        type="error"
        :closable="false"
        show-icon
      />
      <el-form label-width="110px" @submit.prevent="submitSystemDefault">
        <el-form-item label="系统通知收件人" required>
          <el-input
            id="system-default-recipient"
            v-model="systemDefaultRecipient"
            placeholder="admin@example.com"
          />
          <p class="admin-hint">该收件人只用于系统通知，不会改变用户通知的收件人。</p>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeSystemDefault">取消</el-button>
        <el-button type="primary" :disabled="systemDefaultSaving" @click="submitSystemDefault">
          {{ systemDefaultSaving ? '保存中…' : '保存' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="testVisible"
      :title="`测试发送：${testingSource?.name || ''}`"
      width="560px"
      destroy-on-close
      @closed="closeTest"
    >
      <el-alert
        v-if="testError"
        class="admin-page-alert"
        :title="testError"
        type="error"
        :closable="false"
        show-icon
      />
      <el-alert
        v-if="testResult"
        class="admin-page-alert"
        :title="`已发送：${testResult.notificationPluginId} / ${testResult.notificationPluginInstanceId}`"
        type="success"
        :closable="false"
        show-icon
      />
      <el-form label-width="90px" @submit.prevent="submitTest">
        <el-form-item v-if="isDualCapabilityTest" label="通知类别" required>
          <el-select id="test-category" v-model="testForm.category" @change="onTestCategoryChange">
            <el-option label="用户通知" value="USER" />
            <el-option label="系统通知" value="SYSTEM" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="testRecipientVisible" label="收件人" required>
          <el-input
            id="test-recipient"
            v-model="testForm.recipient"
            type="text"
            :placeholder="recipientPlaceholder"
          />
          <p class="admin-hint">{{ recipientHint }}</p>
        </el-form-item>
        <el-form-item label="标题">
          <el-input id="test-title" v-model="testForm.title" type="text" placeholder="系统通知通常需要标题；短信可留空" />
        </el-form-item>
        <el-form-item label="正文" required>
          <el-input id="test-content" v-model="testForm.content" type="textarea" :rows="4" placeholder="通知正文" />
        </el-form-item>
      </el-form>
      <p class="admin-hint">测试发送不会启用实例，也不会改变默认通知源或系统收件人。</p>
      <template #footer>
        <el-button @click="closeTest">关闭</el-button>
        <el-button type="primary" :disabled="testing || !canTest" @click="submitTest">
          {{ testing ? '发送中…' : '发送' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { hasOperation } from '../permissions.js'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowDown,
  CircleCheckFilled,
  Plus,
  Refresh,
  WarningFilled
} from '@element-plus/icons-vue'
import AdminPageHeader from './layout/AdminPageHeader.vue'
import EmptyState from './common/EmptyState.vue'
import {
  deleteNotificationSource,
  errorMessage,
  getNotificationSettings,
  listNotificationPlugins,
  listNotificationSources,
  setDefaultSystemNotificationPlugin,
  setDefaultUserNotificationPlugin,
  setNotificationSourceEnabled,
  testNotificationSource
} from '../api.js'

const emit = defineEmits(['auth-error'])
const router = useRouter()

const plugins = ref([])
const sources = ref([])
const settings = ref({
  defaultUserNotificationPluginId: null,
  defaultSystemNotificationPluginId: null,
  defaultSystemNotificationRecipient: null
})
const loading = ref(false)
const error = ref('')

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

// 摘要区是默认指向的只读投影：一处权威表达，不在插件头重复 badges。
function summarizeDefault(label, pluginId, recipient) {
  if (!pluginId) return { label, text: '未设置', warning: false }
  const group = groups.value.find((item) => item.plugin.notificationPluginId === pluginId)
  if (!group) return { label, text: `${pluginId}（插件未加载）`, warning: true }
  if (!group.enabledSource) {
    return { label, text: `${group.plugin.displayName}（无启用配置）`, warning: true }
  }
  const suffix = recipient ? ` · 收件人 ${recipient}` : ''
  return { label, text: `${group.plugin.displayName} · ${group.enabledSource.name}${suffix}`, warning: false }
}

const summaryItems = computed(() => [
  summarizeDefault('用户通知默认', settings.value.defaultUserNotificationPluginId, null),
  summarizeDefault(
    '系统通知默认',
    settings.value.defaultSystemNotificationPluginId,
    settings.value.defaultSystemNotificationRecipient
  )
])

function supportsUser(plugin) {
  return (plugin.supportedCategories || []).includes('USER')
}

function supportsSystem(plugin) {
  return (plugin.supportedCategories || []).includes('SYSTEM')
}

function capabilityTags(plugin) {
  const categories = plugin.supportedCategories || []
  const tags = []
  if (categories.includes('USER')) tags.push('用户通知')
  if (categories.includes('SYSTEM')) tags.push('系统通知')
  return tags.length ? tags : ['支持：未知']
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
  router.push({
    name: 'settings-notification-new',
    query: pluginId ? { pluginId } : undefined
  })
}

function openDetail(source) {
  router.push({
    name: 'settings-notification-detail',
    params: { instanceId: source.notificationPluginInstanceId }
  })
}

function handleRowCommand(command, row) {
  if (command === 'detail') openDetail(row)
  else if (command === 'delete') remove(row)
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
