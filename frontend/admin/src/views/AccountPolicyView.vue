<template>
  <div>
    <AdminPageHeader
      title="账号策略"
      description="全局密码强度、有效期与登录失败锁定策略；数值段填 0 表示关闭该段。"
    >
      <template #actions>
        <el-button v-if="hasOperation('user-policy', 'update')" type="primary" :loading="saving" @click="handleSave">保存策略</el-button>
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
    <div v-loading="loading" class="admin-card">
      <div class="admin-card-body">
        <el-form label-width="130px" @submit.prevent="handleSave">
          <section>
            <h3 class="policy-section-title">密码策略</h3>
            <el-form-item label="强度档位">
              <el-radio-group :model-value="selectedTier" @change="handleTierChange">
                <el-radio-button value="low">低（至少 6 位）</el-radio-button>
                <el-radio-button value="medium">中（至少 8 位字母+数字）</el-radio-button>
                <el-radio-button value="high">高（12 位四类字符）</el-radio-button>
                <el-radio-button value="custom">自定义表达式</el-radio-button>
              </el-radio-group>
            </el-form-item>
            <el-form-item label="强度表达式">
              <el-input
                v-model="form.passwordRegex"
                type="textarea"
                :rows="2"
                placeholder="密码须全匹配该正则表达式，如 .{6,}"
              />
              <p class="admin-hint">保存时校验表达式可编译；所有设密入口统一按此表达式判定。</p>
            </el-form-item>
            <el-form-item label="有效期天数">
              <el-input-number v-model="form.passwordValidityDays" :min="0" :max="3650" />
              <span class="policy-unit">天，0 表示密码不过期（建议 90 天）</span>
            </el-form-item>
          </section>

          <section class="admin-section">
            <h3 class="policy-section-title">登录失败锁定</h3>
            <el-form-item label="失败窗口">
              <el-input-number v-model="form.lockWindowMinutes" :min="0" :max="1440" />
              <span class="policy-unit">分钟内累计失败（建议 10 分钟）</span>
            </el-form-item>
            <el-form-item label="失败阈值">
              <el-input-number v-model="form.lockMaxFailures" :min="0" :max="100" />
              <span class="policy-unit">次触发锁定，0 表示关闭锁定（建议 5 次）</span>
            </el-form-item>
            <el-form-item label="锁定时长">
              <el-input-number v-model="form.lockDurationMinutes" :min="0" :max="10080" />
              <span class="policy-unit">分钟（建议 30 分钟）</span>
            </el-form-item>
          </section>

          <section class="admin-section">
            <h3 class="policy-section-title">会话策略</h3>
            <el-alert
              title="会话有效期与并发控制将在第二步提供，当前页面不提供编辑。"
              type="info"
              :closable="false"
              show-icon
            />
          </section>
        </el-form>
      </div>
    </div>
  </div>
</template>

<script setup>
import { hasOperation } from '../permissions.js'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import { errorMessage, getUserPolicy, updateUserPolicy } from '../api.js'

const TIER_PRESETS = [
  { key: 'low', regex: '.{6,}' },
  { key: 'medium', regex: '^(?=.*[A-Za-z])(?=.*\\d).{8,}$' },
  { key: 'high', regex: '^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{12,}$' }
]

const loading = ref(true)
const saving = ref(false)
const error = ref('')
const form = reactive({
  passwordRegex: '.{6,}',
  passwordValidityDays: 0,
  lockWindowMinutes: 0,
  lockMaxFailures: 0,
  lockDurationMinutes: 0
})

const selectedTier = computed(() => {
  const preset = TIER_PRESETS.find((item) => item.regex === form.passwordRegex)
  return preset ? preset.key : 'custom'
})

function handleTierChange(tier) {
  const preset = TIER_PRESETS.find((item) => item.key === tier)
  if (preset) {
    form.passwordRegex = preset.regex
  }
}

function applyPolicy(policy) {
  form.passwordRegex = policy?.passwordRegex || '.{6,}'
  form.passwordValidityDays = policy?.passwordValidityDays ?? 0
  form.lockWindowMinutes = policy?.lockWindowMinutes ?? 0
  form.lockMaxFailures = policy?.lockMaxFailures ?? 0
  form.lockDurationMinutes = policy?.lockDurationMinutes ?? 0
}

async function handleSave() {
  saving.value = true
  error.value = ''
  try {
    const response = await updateUserPolicy({ ...form })
    applyPolicy(response.data?.data)
    ElMessage.success('策略已保存')
  } catch (requestError) {
    error.value = errorMessage(requestError)
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  try {
    const response = await getUserPolicy()
    applyPolicy(response.data?.data)
  } catch (requestError) {
    error.value = errorMessage(requestError)
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.policy-section-title {
  margin: 0 0 16px;
  font-size: 15px;
}
.policy-unit {
  margin-left: 8px;
  color: var(--admin-text-tertiary);
  font-size: 13px;
}
</style>
