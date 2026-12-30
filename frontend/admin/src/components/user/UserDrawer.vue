<template>
  <el-drawer
    :model-value="modelValue"
    :title="mode === 'create' ? '新建用户' : '编辑用户'"
    size="540px"
    destroy-on-close
    @update:model-value="$emit('update:modelValue', $event)"
    @closed="$emit('cancel')"
  >
    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      @submit.prevent="submit"
    >
      <el-alert
        v-if="error"
        class="user-drawer-error"
        :title="error"
        type="error"
        :closable="false"
        show-icon
      />

      <section class="admin-section">
        <h3>身份信息</h3>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="工号" prop="employeeNo">
              <el-input
                v-model="form.employeeNo"
                :disabled="mode === 'edit'"
                placeholder="例如 E0001"
              />
              <p class="admin-hint">创建后不可修改，OIDC sub / SAML NameID 使用该值。</p>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="用户名" prop="username">
              <el-input v-model="form.username" placeholder="登录用户名" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="姓名">
              <el-input v-model="form.name" placeholder="真实姓名" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="昵称">
              <el-input v-model="form.nickName" placeholder="显示名优先使用昵称" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="邮箱">
              <el-input v-model="form.email" type="email" placeholder="name@example.com" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="手机号">
              <el-input v-model="form.phone" type="tel" placeholder="11 位手机号" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="性别">
              <el-select v-model="form.gender" placeholder="未填写" style="width: 100%">
                <el-option label="未填写" :value="null" />
                <el-option label="男" :value="1" />
                <el-option label="女" :value="2" />
                <el-option label="其他" :value="3" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col v-if="mode === 'create'" :span="12">
            <el-form-item label="创建后状态">
              <el-checkbox v-model="form.enabled">创建后启用</el-checkbox>
            </el-form-item>
          </el-col>
        </el-row>
      </section>

      <section v-if="mode === 'edit' && user" class="admin-section">
        <h3>头像</h3>
        <div class="user-drawer-avatar">
          <img
            v-if="avatarFileId"
            :src="userAvatarUrl({ ...user, avatarFileId })"
            alt="头像"
            class="user-drawer-avatar-img"
          />
          <el-avatar v-else :size="56">{{ avatarInitial }}</el-avatar>
          <el-upload
            v-if="hasOperation('user', 'update')"
            :http-request="handleAvatarUpload"
            :before-upload="beforeAvatarUpload"
            accept="image/png,image/jpeg,image/webp"
            :show-file-list="false"
          >
            <el-button :loading="avatarUploading">更换头像</el-button>
          </el-upload>
        </div>
        <p class="admin-hint">支持 PNG / JPEG / WebP，大小不超过 5 MiB；更换后立即生效。</p>
      </section>

      <section class="admin-section">
        <h3>部门归属</h3>

        <el-form-item label="主部门" prop="primaryDeptId">
          <el-tree-select
            v-model="form.primaryDeptId"
            :data="primaryTree"
            :props="treeProps"
            check-strictly
            :render-after-expand="false"
            placeholder="选择主部门"
            style="width: 100%"
          />
        </el-form-item>

        <el-form-item label="兼职部门">
          <el-tree-select
            v-model="form.partTimeDeptIds"
            :data="partTimeTree"
            :props="treeProps"
            multiple
            show-checkbox
            check-strictly
            collapse-tags
            collapse-tags-tooltip
            :max-collapse-tags="2"
            :render-after-expand="false"
            placeholder="选择兼职部门"
            style="width: 100%"
          />
          <p class="admin-hint">主部门不能重复选择；留空表示没有兼职部门。</p>
        </el-form-item>
      </section>

      <section class="admin-section">
        <h3>扩展信息</h3>
        <DictionaryFields
          v-if="modelValue"
          :key="dictKey"
          v-model="dicts"
          type="USER"
          @status-change="dictStatus = $event"
          @validity-change="dictValid = $event"
        />
      </section>

      <section v-if="mode === 'create'" class="admin-section">
        <h3>登录方式</h3>
        <el-alert
          title="新用户创建后不设初始密码：请提示其先使用短信、邮箱或外部认证登录，再在用户门户自行设置密码。忘记密码且无其它认证方式时，可由管理员重置。"
          type="info"
          :closable="false"
          show-icon
        />
      </section>

      <section v-if="mode === 'edit' && user" class="admin-section">
        <h3>凭据状态（只读）</h3>
        <el-form-item label="密码过期时间">
          <span>{{ formatEpochSeconds(user.passwordExpiredTime) }}</span>
        </el-form-item>
        <el-form-item label="锁定截止时间">
          <span>{{ formatEpochSeconds(user.accountLockedDeadline) }}</span>
          <p class="admin-hint">自动锁定由登录失败策略触发，可在列表操作中解除；管理员锁定请使用账号锁定开关。</p>
        </el-form-item>
      </section>
    </el-form>

    <template #footer>
      <div class="user-drawer-footer">
        <el-button @click="$emit('update:modelValue', false)">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">
          {{ saving ? '保存中...' : '保存' }}
        </el-button>
      </div>
    </template>
  </el-drawer>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { errorMessage, uploadUserAvatar, userAvatarUrl } from '../../api.js'
import { cloneDepartmentTree } from '../../utils/departmentTree.js'
import { hasOperation } from '../../permissions.js'
import DictionaryFields from '../dictionary/DictionaryFields.vue'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  mode: { type: String, default: 'create' },
  user: { type: Object, default: null },
  departmentTree: { type: Array, default: () => [] },
  presetDeptId: { type: String, default: '' },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['update:modelValue', 'submit', 'cancel', 'avatar-changed'])

const avatarFileId = ref(null)
const avatarUploading = ref(false)
const dicts = ref({})
const dictStatus = ref('loading')
const dictValid = ref(true)
const dictKey = ref(0)
const avatarInitial = computed(() => {
  const text = form.nickName || form.name || form.username || '?'
  return text.slice(0, 1).toUpperCase()
})

const formRef = ref(null)
const form = reactive({
  employeeNo: '',
  username: '',
  name: '',
  nickName: '',
  email: '',
  phone: '',
  gender: null,
  enabled: true,
  primaryDeptId: '',
  partTimeDeptIds: []
})

const treeProps = {
  label: 'name',
  value: 'id',
  children: 'children',
  disabled: 'disabled'
}

const rules = computed(() => ({
  employeeNo:
    props.mode === 'create'
      ? [{ required: true, message: '请输入工号', trigger: 'blur' }]
      : [],
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  primaryDeptId: [{ required: true, message: '请选择主部门', trigger: 'change' }]
}))

const primaryTree = computed(() =>
  cloneDepartmentTree(props.departmentTree, (node) => Boolean(node.archived))
)

const partTimeTree = computed(() =>
  cloneDepartmentTree(
    props.departmentTree,
    (node) => Boolean(node.archived) || String(node.id) === String(form.primaryDeptId)
  )
)

watch(
  () => [props.modelValue, props.user, props.presetDeptId, props.mode],
  () => {
    if (!props.modelValue) return
    dictKey.value += 1
    dictStatus.value = 'loading'
    dictValid.value = true
    if (props.mode === 'edit' && props.user) {
      dicts.value = { ...(props.user.dicts || {}) }
      const departments = props.user.departments || []
      const primary = departments.find((dept) => dept.primary)
      form.employeeNo = props.user.employeeNo || ''
      form.username = props.user.username || ''
      form.name = props.user.name || ''
      form.nickName = props.user.nickName || ''
      form.email = props.user.email || ''
      form.phone = props.user.phone || ''
      form.gender = props.user.gender ?? null
      form.enabled = props.user.enabled
      form.primaryDeptId = primary ? String(primary.deptId) : ''
      form.partTimeDeptIds = departments
        .filter((dept) => !dept.primary)
        .map((dept) => String(dept.deptId))
      avatarFileId.value = props.user.avatarFileId || null
      return
    }
    avatarFileId.value = null
    dicts.value = {}
    form.employeeNo = ''
    form.username = ''
    form.name = ''
    form.nickName = ''
    form.email = ''
    form.phone = ''
    form.gender = null
    form.enabled = true
    form.primaryDeptId = props.presetDeptId || ''
    form.partTimeDeptIds = []
  },
  { immediate: true }
)

watch(
  () => form.primaryDeptId,
  (value) => {
    form.partTimeDeptIds = form.partTimeDeptIds.filter((id) => String(id) !== String(value))
  }
)

function beforeAvatarUpload(file) {
  const allowed = ['image/png', 'image/jpeg', 'image/webp']
  if (!allowed.includes(file.type)) {
    ElMessage.error('仅支持 PNG、JPEG、WebP 图片。')
    return false
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('头像大小不能超过 5 MiB。')
    return false
  }
  return true
}

async function handleAvatarUpload(options) {
  avatarUploading.value = true
  try {
    const response = await uploadUserAvatar(props.user.id, options.file)
    avatarFileId.value = response.data?.data?.avatarFileId || null
    ElMessage.success('头像已更换。')
    emit('avatar-changed')
    options.onSuccess()
  } catch (requestError) {
    ElMessage.error(errorMessage(requestError))
    options.onError(requestError)
  } finally {
    avatarUploading.value = false
  }
}

function formatEpochSeconds(value) {
  if (value == null) {
    return '未设置'
  }
  const date = new Date(Number(value) * 1000)
  const pad = (part) => String(part).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (dictStatus.value === 'ready' && !dictValid.value) {
    ElMessage.error('请修正扩展字段内容')
    return
  }
  const payload = {
    username: form.username.trim(),
    name: form.name.trim() || null,
    nickName: form.nickName.trim() || null,
    email: form.email.trim() || null,
    phone: form.phone.trim() || null,
    gender: form.gender,
    primaryDeptId: form.primaryDeptId,
    partTimeDeptIds: form.partTimeDeptIds
  }
  if (props.mode === 'create') {
    payload.employeeNo = form.employeeNo.trim()
    payload.enabled = form.enabled
    // 建号不设初始密码：后端固定以空密码建凭据行，用户经其它认证源登入后自助设密。
    payload.password = null
  }
  if (dictStatus.value === 'ready' && Object.keys(dicts.value || {}).length > 0) {
    payload.dicts = dicts.value
  }
  emit('submit', payload)
}
</script>

<style scoped>
.user-drawer-avatar {
  display: flex;
  align-items: center;
  gap: 12px;
}
.user-drawer-avatar-img {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  object-fit: cover;
}
.user-drawer-error {
  margin-bottom: 16px;
}

.user-drawer-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
