<template>
  <div>
    <AdminPageHeader :title="title" :description="description">
      <template #actions>
        <el-button :loading="loading" @click="load">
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

    <div class="admin-card admin-table-card">
      <div class="admin-filter-band">
      <el-form :inline="true" @submit.prevent="handleSearch">
        <el-form-item label="时间">
          <el-date-picker
            v-model="dateRange"
            type="datetimerange"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
          />
        </el-form-item>
        <el-form-item label="操作者">
          <el-input v-model="filters.actorId" clearable placeholder="用户或管理员 ID" />
        </el-form-item>
        <el-form-item label="动作">
          <el-input v-model="filters.action" clearable placeholder="如 authn.login.completed" />
        </el-form-item>
        <el-form-item label="目标">
          <el-input v-model="filters.targetId" clearable placeholder="目标 ID" />
        </el-form-item>
        <el-form-item label="结果">
          <el-select v-model="filters.outcome" clearable placeholder="全部" style="width: 120px">
            <el-option label="成功" value="SUCCESS" />
            <el-option label="失败" value="FAILURE" />
            <el-option label="拒绝" value="DENIED" />
          </el-select>
        </el-form-item>
        <el-form-item label="结果码">
          <el-input v-model="filters.resultCode" clearable placeholder="稳定错误码" />
        </el-form-item>
        <el-form-item label="详情关键词">
          <el-input v-model="filters.detailKeyword" clearable placeholder="详情内容关键词（至少 2 个字符）" />
        </el-form-item>
        <el-form-item label="IP">
          <el-input v-model="filters.ip" clearable placeholder="客户端 IP" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="handleSearch">查询</el-button>
          <el-button @click="reset">重置</el-button>
        </el-form-item>
      </el-form>
      </div>
      <el-table v-loading="loading" :data="items" row-key="eventId">
        <el-table-column label="时间" width="180">
          <template #default="{ row }">
            <span class="admin-secondary-text">{{ formatTime(row.occurredAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类别" width="110">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ categoryLabel(row.category) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="动作" min-width="200">
          <template #default="{ row }">
            <span class="audit-action">{{ row.action }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="90">
          <template #default="{ row }">
            <el-tag :type="outcomeType(row.outcome)" size="small">{{ outcomeLabel(row.outcome) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作者" min-width="150">
          <template #default="{ row }">
            <div class="admin-primary-cell">
              <span>{{ row.actorName || row.actorId || '—' }}</span>
              <span v-if="row.actorName && row.actorId" class="admin-secondary-text">
                {{ row.actorId }}
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="目标" min-width="150">
          <template #default="{ row }">
            <div class="admin-primary-cell">
              <span>{{ row.targetName || row.targetId || '—' }}</span>
              <span v-if="row.targetType" class="admin-secondary-text">{{ row.targetType }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="IP" width="140">
          <template #default="{ row }">
            <span class="admin-secondary-text">{{ row.ip || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结果码" min-width="150">
          <template #default="{ row }">
            <span v-if="row.resultCode" class="admin-secondary-text">{{ row.resultCode }}</span>
            <span v-else class="admin-secondary-text">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right" align="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>

        <template #empty>
          <EmptyState title="暂无审计记录" description="当前筛选条件下没有匹配事件。" />
        </template>
      </el-table>

      <div class="audit-pagination">
        <el-pagination
          v-model:current-page="page"
          :page-size="size"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="load"
        />
      </div>
    </div>

    <el-drawer v-model="detailVisible" title="审计详情" size="560px" destroy-on-close>
      <div v-if="detail" class="audit-detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="事件 ID">{{ detail.eventId }}</el-descriptions-item>
          <el-descriptions-item label="时间">{{ formatTime(detail.occurredAt) }}</el-descriptions-item>
          <el-descriptions-item label="类别">{{ categoryLabel(detail.category) }}</el-descriptions-item>
          <el-descriptions-item label="动作">{{ detail.action }}</el-descriptions-item>
          <el-descriptions-item label="结果">
            <el-tag :type="outcomeType(detail.outcome)" size="small">
              {{ outcomeLabel(detail.outcome) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="操作者">
            {{ detail.actorName || detail.actorId || '—' }}（{{ detail.actorType }}）
          </el-descriptions-item>
          <el-descriptions-item label="目标">
            {{ detail.targetName || detail.targetId || '—' }}（{{ detail.targetType || '—' }}）
          </el-descriptions-item>
          <el-descriptions-item label="应用实例">
            {{ detail.applicationInstanceId || '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="认证源实例">
            {{ detail.authnSourceInstanceId || '—' }}
          </el-descriptions-item>
          <el-descriptions-item label="登录态">{{ detail.loginStateId || '—' }}</el-descriptions-item>
          <el-descriptions-item label="追踪标识">{{ detail.traceId || '—' }}</el-descriptions-item>
          <el-descriptions-item label="IP">{{ detail.ip || '—' }}</el-descriptions-item>
          <el-descriptions-item label="User-Agent">{{ detail.userAgent || '—' }}</el-descriptions-item>
          <el-descriptions-item label="请求路径">{{ detail.requestPath || '—' }}</el-descriptions-item>
          <el-descriptions-item label="结果码">{{ detail.resultCode || '—' }}</el-descriptions-item>
        </el-descriptions>
        <h4 class="audit-detail-title">详情</h4>
        <pre class="audit-detail-json">{{ formatDetail(detail.detailJson) }}</pre>
      </div>
      <EmptyState v-else title="未加载到详情" description="请重新选择一条审计事件。" />
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import EmptyState from '../components/common/EmptyState.vue'
import { errorMessage, getAuditEvent, listAuditEvents } from '../api.js'

const props = defineProps({
  categories: { type: Array, required: true },
  title: { type: String, required: true },
  description: { type: String, required: true }
})

const loading = ref(false)
const error = ref('')
const items = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const dateRange = ref([])
const filters = reactive({
  actorId: '',
  action: '',
  targetId: '',
  outcome: '',
  resultCode: '',
  detailKeyword: '',
  ip: ''
})

const detailVisible = ref(false)
const detail = ref(null)

function categoryLabel(value) {
  return {
    AUTHN: '认证',
    SESSION: '会话',
    APP_ACCESS: '准入',
    ADMIN_OP: '管理操作'
  }[value] || value
}

function outcomeLabel(value) {
  return { SUCCESS: '成功', FAILURE: '失败', DENIED: '拒绝' }[value] || value
}

function outcomeType(value) {
  return { SUCCESS: 'success', FAILURE: 'danger', DENIED: 'warning' }[value] || 'info'
}

function formatTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString()
}

function formatDetail(value) {
  if (!value) return '{}'
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch (ignored) {
    return value
  }
}

function buildParams() {
  const params = {
    category: props.categories.join(','),
    page: page.value,
    size: size.value
  }
  if (dateRange.value?.length === 2) {
    params.occurredFrom = dateRange.value[0].toISOString()
    params.occurredTo = dateRange.value[1].toISOString()
  }
  for (const key of ['actorId', 'action', 'targetId', 'outcome', 'resultCode', 'detailKeyword', 'ip']) {
    if (filters[key]) {
      params[key] = filters[key]
    }
  }
  return params
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const response = await listAuditEvents(buildParams())
    const data = response.data?.data
    items.value = data?.items || []
    total.value = data?.total || 0
  } catch (requestError) {
    error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  page.value = 1
  load()
}

function reset() {
  dateRange.value = []
  Object.keys(filters).forEach((key) => {
    filters[key] = ''
  })
  page.value = 1
  items.value = []
  total.value = 0
  detailVisible.value = false
  detail.value = null
  load()
}

async function openDetail(row) {
  detail.value = null
  detailVisible.value = true
  try {
    const response = await getAuditEvent(row.eventId)
    detail.value = response.data?.data || null
  } catch (requestError) {
    error.value = errorMessage(requestError)
  }
}

onMounted(load)

// 登录审计与操作日志是两个路由共用本组件，切换时实例被复用、onMounted 不再执行，
// 必须监听 categories 变化后重置筛选并按新类别重新加载，否则列表一直停留在上一页数据。
watch(() => props.categories.join(','), reset)
</script>

<style scoped>
.audit-action {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 13px;
}
.audit-pagination {
  display: flex;
  justify-content: flex-end;
  padding: 12px 18px 16px;
  border-top: 1px solid var(--admin-border);
}
.audit-detail {
  display: grid;
  gap: 16px;
}
.audit-detail-title {
  margin: 0;
}
.audit-detail-json {
  margin: 0;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
