<template>
  <div>
    <AdminPageHeader
      title="密钥管理"
      description="管理 OIDC id_token 签名与 SAML IdP 断言签名的全局密钥。"
    >
      <template #actions>
        <el-button :loading="loading" @click="loadAll">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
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

    <div v-loading="loading">
      <EmptyState
        v-if="!loading && plugins.length === 0"
        title="没有可管理的签名密钥"
        description="OIDC 或 SAML 插件未加载，或未暴露全局签名密钥。"
      />

      <section
        v-for="plugin in plugins"
        :key="plugin.pluginId"
        class="admin-card signing-key-card"
      >
        <div class="signing-key-header">
          <div class="signing-key-title">
            <h2>{{ plugin.displayName }}</h2>
            <p class="admin-secondary-text">
              {{ plugin.pluginDisplayName }} · {{ plugin.algorithm }}
            </p>
          </div>
          <div class="admin-actions">
            <el-button @click="openPublication(plugin)">查看发布端点</el-button>
            <el-tooltip
              :disabled="!hasNext(plugin)"
              content="已有 NEXT 密钥，请先激活或停用它"
              placement="top"
            >
              <span>
                <el-button v-if="hasOperation('signing-key', 'rotate')" type="primary" :disabled="busy || hasNext(plugin)" @click="rotate(plugin)">
                  轮转
                </el-button>
              </span>
            </el-tooltip>
            <el-button v-if="hasOperation('signing-key', 'emergency-rotate')" type="danger" plain :disabled="busy" @click="openEmergency(plugin)">
              紧急轮转
            </el-button>
          </div>
        </div>

        <el-table v-loading="busy" :data="plugin.keys" row-key="keyId">
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small" round>
                {{ statusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="密钥标识" min-width="240">
            <template #default="{ row }">
              <code class="org-detail-code">{{ row.keyId }}</code>
              <el-button link type="primary" size="small" @click="copy(row.keyId)">复制</el-button>
            </template>
          </el-table-column>

          <el-table-column label="时间" min-width="260">
            <template #default="{ row }">
              <div class="admin-secondary-text">创建 {{ formatTime(row.createdAt) }}</div>
              <div v-if="row.activatedAt" class="admin-secondary-text">
                激活 {{ formatTime(row.activatedAt) }}
              </div>
              <div v-if="row.retiredAt" class="admin-secondary-text">
                退役 {{ formatTime(row.retiredAt) }}
              </div>
              <div v-if="row.disabledAt" class="admin-secondary-text">
                停用 {{ formatTime(row.disabledAt) }}
              </div>
              <div v-if="row.notAfter" class="admin-secondary-text">
                证书到期 {{ formatTime(row.notAfter) }}
              </div>
            </template>
          </el-table-column>

          <el-table-column label="原因" width="150">
            <template #default="{ row }">{{ row.reason || '-' }}</template>
          </el-table-column>

          <el-table-column label="操作" width="240" fixed="right" align="right">
            <template #default="{ row }">
              <div class="admin-actions">
                <el-button
                  v-if="row.status === 'NEXT' && hasOperation('signing-key', 'activate')"
                  link
                  type="primary"
                  size="small"
                  @click="activate(plugin, row)"
                >
                  激活
                </el-button>
                <el-button
                  v-if="(row.status === 'NEXT' || row.status === 'RETIRED') && hasOperation('signing-key', 'disable')"
                  link
                  size="small"
                  @click="disable(plugin, row)"
                >
                  停用
                </el-button>
                <el-tooltip
                  v-if="row.status === 'ACTIVE'"
                  content="请先激活另一把密钥，或使用紧急轮转"
                  placement="top"
                >
                  <span>
                    <el-button link size="small" disabled>停用</el-button>
                  </span>
                </el-tooltip>
                <el-button
                  v-if="row.status === 'DISABLED' && hasOperation('signing-key', 'destroy')"
                  link
                  type="danger"
                  size="small"
                  @click="destroy(plugin, row)"
                >
                  销毁
                </el-button>
                <el-button link size="small" @click="viewPublicMaterial(plugin, row)">
                  公钥/证书
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <p class="signing-key-hint">
          同一时间只有 ACTIVE 密钥用于新签名；NEXT/RETIRED 公钥继续发布用于验签。
          停用不会追溯撤销已签发令牌，已签发令牌/断言在到期前仍可能被接受。
        </p>
      </section>
    </div>

    <el-dialog v-model="materialVisible" title="公钥/证书" width="760px">
      <p class="admin-secondary-text">{{ materialTitle }} · {{ materialFormat }}</p>
      <el-input v-model="materialValue" type="textarea" :rows="16" readonly />
      <template #footer>
        <el-button @click="materialVisible = false">关闭</el-button>
        <el-button type="primary" @click="copy(materialValue)">复制</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="emergencyVisible" title="紧急轮转" width="560px">
      <el-alert
        type="error"
        :closable="false"
        show-icon
        title="旧公钥将立即从发布端点移除，旧密钥签发的令牌/断言可能立即验签失败。"
      />
      <el-form label-width="80px" class="signing-key-emergency-form">
        <el-form-item label="原因">
          <el-select v-model="emergencyReason" placeholder="请选择原因" style="width: 100%">
            <el-option label="私钥泄露" value="PRIVATE_KEY_LEAK" />
            <el-option label="疑似泄露" value="SUSPECTED_LEAK" />
            <el-option label="合规要求" value="COMPLIANCE" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="emergencyVisible = false">取消</el-button>
        <el-button
          type="danger"
          :loading="busy"
          :disabled="!emergencyReason"
          @click="emergencyRotate"
        >
          确认紧急轮转
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { hasOperation } from '../../permissions.js'
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../../components/layout/AdminPageHeader.vue'
import EmptyState from '../../components/common/EmptyState.vue'
import {
  activateSigningKey,
  destroySigningKey,
  disableSigningKey,
  emergencyRotateSigningKey,
  errorMessage,
  listSigningKeys,
  rotateSigningKey
} from '../../api.js'

const plugins = ref([])
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const materialVisible = ref(false)
const materialTitle = ref('')
const materialFormat = ref('')
const materialValue = ref('')
const emergencyVisible = ref(false)
const emergencyPurpose = ref(null)
const emergencyReason = ref('')

onMounted(loadAll)

async function loadAll() {
  loading.value = true
  error.value = ''
  try {
    // 页面只消费宿主聚合视图；401/503 交给管理端壳层统一处理，这里不重复弹错。
    const response = await listSigningKeys()
    plugins.value = response.data.data || []
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      error.value = errorMessage(requestError)
    }
  } finally {
    loading.value = false
  }
}

function isAuthError(requestError) {
  const status = requestError?.response?.status
  return status === 401 || status === 503
}

function hasNext(plugin) {
  return (plugin.keys || []).some((key) => key.status === 'NEXT')
}

function statusLabel(status) {
  return {
    NEXT: '待激活',
    ACTIVE: '使用中',
    RETIRED: '已退役',
    DISABLED: '已停用',
    DESTROYED: '已销毁'
  }[status] || status
}

function statusType(status) {
  return {
    NEXT: 'info',
    ACTIVE: 'success',
    RETIRED: 'warning',
    DISABLED: 'danger',
    DESTROYED: 'danger'
  }[status] || 'info'
}

function formatTime(value) {
  if (!value) return '-'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

async function copy(value) {
  if (!value) return
  try {
    await navigator.clipboard.writeText(value)
    ElMessage.success('已复制')
  } catch {
    ElMessage.error('复制失败，请手动选择文本')
  }
}

function openPublication(plugin) {
  if (plugin.publicationPath) {
    window.open(plugin.publicationPath, '_blank', 'noopener')
  }
}

function viewPublicMaterial(plugin, key) {
  materialTitle.value = `${plugin.displayName} · ${key.keyId}`
  materialFormat.value = key.publicMaterialFormat || '-'
  materialValue.value = key.publicMaterial || ''
  materialVisible.value = true
}

async function rotate(plugin) {
  // 轮转只生成 NEXT 并发布公钥，不切换签名密钥；真正切换发生在“激活”。
  try {
    await ElMessageBox.confirm(
      '将生成一把 NEXT 密钥并立即发布公钥，新密钥尚不用于签名。确定继续？',
      '轮转签名密钥',
      { type: 'warning', confirmButtonText: '生成本密钥', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  await run(() => rotateSigningKey(plugin.pluginId), '已生成 NEXT 密钥')
}

async function activate(plugin, key) {
  // 激活才切换 ACTIVE；旧 ACTIVE 会转 RETIRED，仍发布公钥供旧令牌/断言验签。
  const samlHint = plugin.pluginId === 'saml'
    ? '请确认所有 SAML SP 已信任新证书，否则轮转后旧断言可能无法验签。'
    : '请确认 OIDC 客户端已能刷新 JWKS。'
  try {
    await ElMessageBox.confirm(
      `激活后新令牌/断言将使用该密钥，当前 ACTIVE 会转为 RETIRED。${samlHint}`,
      '激活签名密钥',
      { type: 'warning', confirmButtonText: '激活', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  await run(
    () => activateSigningKey(plugin.pluginId, key.keyId),
    '密钥已激活'
  )
}

async function disable(plugin, key) {
  // 停用只停止签名并从发布端点移除；不提供追溯撤销，已签发令牌/断言在到期前仍可能被接受。
  try {
    await ElMessageBox.confirm(
      '停用后该密钥不再签名，并从 JWKS/metadata 移除公钥。已签发令牌/断言在到期前仍可能被验证方接受。确定继续？',
      '停用签名密钥',
      { type: 'warning', confirmButtonText: '停用', cancelButtonText: '取消' }
    )
  } catch {
    return
  }
  await run(
    () => disableSigningKey(plugin.pluginId, key.keyId),
    '密钥已停用'
  )
}

async function destroy(plugin, key) {
  // 销毁会删除私钥材料且不可恢复；要求输入完整 keyId，避免误点。
  let input
  try {
    const result = await ElMessageBox.prompt(
      `将永久删除该密钥的私钥材料，无法恢复。请输入完整 keyId 确认：${key.keyId}`,
      '销毁签名密钥',
      {
        type: 'error',
        confirmButtonText: '永久销毁',
        cancelButtonText: '取消',
        inputPlaceholder: key.keyId,
        inputValidator: (value) => value === key.keyId || '请输入完整 keyId'
      }
    )
    input = result.value
  } catch {
    return
  }
  if (input !== key.keyId) return
  await run(
    () => destroySigningKey(plugin.pluginId, key.keyId),
    '密钥已销毁'
  )
}

function openEmergency(plugin) {
  emergencyPurpose.value = plugin
  emergencyReason.value = ''
  emergencyVisible.value = true
}

async function emergencyRotate() {
  if (!emergencyPurpose.value || !emergencyReason.value) return
  // 紧急轮转是一次组合操作：优先复用 NEXT，立即激活并停用旧 ACTIVE；旧公钥立即从发布端点移除。
  const plugin = emergencyPurpose.value
  busy.value = true
  try {
    await emergencyRotateSigningKey(plugin.pluginId, emergencyReason.value)
    emergencyVisible.value = false
    ElMessage.success('紧急轮转已完成，旧公钥已从发布端点移除')
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  } finally {
    busy.value = false
  }
}

async function run(action, successMessage) {
  busy.value = true
  try {
    await action()
    ElMessage.success(successMessage)
    // 操作成功后统一刷新列表，保证页面看到的状态与后端 key set 一致。
    await loadAll()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  } finally {
    busy.value = false
  }
}
</script>

<style scoped>
.signing-key-card {
  padding: 20px;
  margin-bottom: 18px;
}

.signing-key-header {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.signing-key-title {
  min-width: 0;
}

.signing-key-title h2 {
  margin: 0 0 6px;
  font-size: 18px;
}

.signing-key-title p {
  margin: 0;
}

.signing-key-hint {
  margin: 14px 0 0;
  color: var(--admin-text-secondary);
  font-size: 12px;
  line-height: 1.6;
}

.signing-key-emergency-form {
  margin-top: 18px;
}
</style>
