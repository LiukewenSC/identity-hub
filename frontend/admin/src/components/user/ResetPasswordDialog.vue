<template>
  <el-dialog
    :model-value="modelValue"
    title="重置密码"
    width="420px"
    destroy-on-close
    @update:model-value="$emit('update:modelValue', $event)"
    @closed="$emit('cancel')"
  >
    <p class="reset-password-tip">
      为用户 <strong>{{ user?.displayName || user?.username }}</strong> 设置新密码；密码只保存哈希，保存后不会回显。
    </p>

    <el-alert
      v-if="error"
      class="reset-password-error"
      :title="error"
      type="error"
      :closable="false"
      show-icon
    />

    <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
      <el-form-item label="新密码" prop="password">
        <el-input v-model="form.password" type="password" show-password autocomplete="new-password" placeholder="输入新密码" />
      </el-form-item>
      <el-form-item label="确认新密码" prop="confirmPassword">
        <el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" placeholder="再次输入新密码" />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="$emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">
        {{ saving ? '保存中...' : '保存' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { reactive, ref, watch } from 'vue'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  user: { type: Object, default: null },
  saving: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['update:modelValue', 'submit', 'cancel'])

const formRef = ref(null)
const form = reactive({
  password: '',
  confirmPassword: ''
})

const rules = {
  password: [{ required: true, message: '请输入新密码', trigger: 'blur' }],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.password) {
          callback(new Error('两次输入的密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      form.password = ''
      form.confirmPassword = ''
    }
  }
)

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  emit('submit', form.password)
}
</script>

<style scoped>
.reset-password-tip {
  margin: 0 0 16px;
  color: var(--admin-text-secondary);
  font-size: 13px;
}

.reset-password-error {
  margin-bottom: 14px;
}
</style>
