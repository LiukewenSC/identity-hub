<template>
  <form class="admin-form" @submit.prevent="submit">
    <div v-if="error" class="admin-error">{{ error }}</div>

    <section class="admin-section">
      <h3>身份信息</h3>

      <div class="admin-row">
        <div class="admin-field">
          <label for="user-employee-no">工号 <span class="admin-required">*</span></label>
          <input
            id="user-employee-no"
            v-model="form.employeeNo"
            type="text"
            :readonly="mode === 'edit'"
            placeholder="例如 E0001"
          />
          <p class="admin-hint">创建后不可修改，OIDC sub / SAML NameID 使用该值。</p>
        </div>
        <div class="admin-field">
          <label for="user-username">用户名 <span class="admin-required">*</span></label>
          <input id="user-username" v-model="form.username" type="text" placeholder="登录用户名" />
        </div>
      </div>

      <div class="admin-row">
        <div class="admin-field">
          <label for="user-name">姓名</label>
          <input id="user-name" v-model="form.name" type="text" placeholder="真实姓名" />
        </div>
        <div class="admin-field">
          <label for="user-nick-name">昵称</label>
          <input id="user-nick-name" v-model="form.nickName" type="text" placeholder="显示名优先使用昵称" />
        </div>
      </div>

      <div class="admin-row">
        <div class="admin-field">
          <label for="user-email">邮箱</label>
          <input id="user-email" v-model="form.email" type="email" placeholder="name@example.com" />
        </div>
        <div class="admin-field">
          <label for="user-phone">手机号</label>
          <input id="user-phone" v-model="form.phone" type="tel" placeholder="11 位手机号" />
        </div>
      </div>

      <div class="admin-row">
        <div class="admin-field">
          <label for="user-gender">性别</label>
          <select id="user-gender" v-model.number="form.gender">
            <option :value="null">未填写</option>
            <option :value="1">男</option>
            <option :value="2">女</option>
            <option :value="3">其他</option>
          </select>
        </div>
        <label v-if="mode === 'create'" class="admin-checkbox admin-field-checkbox">
          <input v-model="form.enabled" type="checkbox" />
          <span>创建后启用</span>
        </label>
      </div>
    </section>

    <section class="admin-section">
      <h3>部门归属</h3>

      <div class="admin-field">
        <label for="user-primary-dept">主部门 <span class="admin-required">*</span></label>
        <select id="user-primary-dept" v-model.number="form.primaryDeptId">
          <option :value="null">请选择主部门</option>
          <option v-for="dept in departments" :key="dept.id" :value="dept.id">
            {{ dept.deptCode }} · {{ dept.name }}
          </option>
        </select>
      </div>

      <div class="admin-field">
        <label for="user-part-time-depts">兼职部门</label>
        <select id="user-part-time-depts" v-model="form.partTimeDeptIds" multiple size="6">
          <option
            v-for="dept in departments"
            :key="dept.id"
            :value="dept.id"
            :disabled="dept.id === form.primaryDeptId"
          >
            {{ dept.deptCode }} · {{ dept.name }}
          </option>
        </select>
        <p class="admin-hint">按住 Ctrl / Cmd 可多选；主部门不能重复选择。</p>
      </div>
    </section>

    <section v-if="mode === 'create'" class="admin-section">
      <h3>初始密码</h3>
      <div class="admin-field">
        <label for="user-password">密码</label>
        <input
          id="user-password"
          v-model="form.password"
          type="password"
          autocomplete="new-password"
          placeholder="留空表示只使用外部认证、邮箱或短信登录"
        />
        <p class="admin-hint">只在创建时提交一次，保存后不会回显。</p>
      </div>
    </section>

    <div class="admin-form-actions">
      <button type="button" class="admin-btn admin-btn-outline" @click="$emit('cancel')">取消</button>
      <button type="submit" class="admin-btn admin-btn-primary" :disabled="saving || !canSave">
        {{ saving ? '保存中…' : '保存' }}
      </button>
    </div>
  </form>
</template>

<script setup>
import { computed, reactive, watch } from 'vue'

const props = defineProps({
  user: { type: Object, default: null },
  departments: { type: Array, default: () => [] },
  mode: { type: String, default: 'create' },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['submit', 'cancel'])

const form = reactive({
  employeeNo: '',
  username: '',
  name: '',
  nickName: '',
  email: '',
  phone: '',
  gender: null,
  enabled: true,
  password: '',
  primaryDeptId: null,
  partTimeDeptIds: []
})

const canSave = computed(() =>
  (props.mode === 'edit' || form.employeeNo.trim() !== '') &&
  form.username.trim() !== '' &&
  form.primaryDeptId !== null
)

watch(() => props.user, (user) => {
  if (!user) {
    resetForm()
    return
  }
  const primary = (user.departments || []).find((dept) => dept.primary)
  form.employeeNo = user.employeeNo || ''
  form.username = user.username || ''
  form.name = user.name || ''
  form.nickName = user.nickName || ''
  form.email = user.email || ''
  form.phone = user.phone || ''
  form.gender = user.gender ?? null
  form.enabled = user.enabled
  form.password = ''
  form.primaryDeptId = primary ? primary.deptId : null
  form.partTimeDeptIds = (user.departments || [])
    .filter((dept) => !dept.primary)
    .map((dept) => dept.deptId)
}, { immediate: true })

function resetForm() {
  form.employeeNo = ''
  form.username = ''
  form.name = ''
  form.nickName = ''
  form.email = ''
  form.phone = ''
  form.gender = null
  form.enabled = true
  form.password = ''
  form.primaryDeptId = null
  form.partTimeDeptIds = []
}

function submit() {
  if (!canSave.value) return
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
    payload.password = form.password.trim() || null
  }
  emit('submit', payload)
}
</script>
