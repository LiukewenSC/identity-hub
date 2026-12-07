<template>
  <div class="admin-field">
    <label :for="inputId">
      {{ field.label }}
      <span v-if="field.required" class="admin-required">*</span>
    </label>
    <p v-if="field.help" class="admin-help">{{ field.help }}</p>

    <template v-if="field.secret">
      <input
        :id="inputId"
        type="password"
        autocomplete="new-password"
        :value="modelValue ?? ''"
        :disabled="disabled"
        :placeholder="secretConfigured ? '已配置，留空保持不变' : (field.placeholder || '')"
        @input="emitString"
      />
      <p v-if="secretConfigured" class="admin-hint">已配置。留空保持不变。</p>
    </template>

    <template v-else-if="field.type === 'textarea'">
      <textarea :id="inputId" :value="modelValue ?? ''" :disabled="disabled" @input="emitString"></textarea>
    </template>

    <template v-else-if="field.type === 'number'">
      <input
        :id="inputId"
        type="number"
        :value="modelValue ?? ''"
        :disabled="disabled"
        :min="field.min ?? undefined"
        :max="field.max ?? undefined"
        @input="emitNumber"
      />
    </template>

    <template v-else-if="field.type === 'boolean'">
      <label class="admin-checkbox">
        <input :id="inputId" type="checkbox" :checked="!!modelValue" :disabled="disabled" @change="emitBoolean" />
        <span>{{ field.placeholder || '启用' }}</span>
      </label>
    </template>

    <template v-else-if="field.type === 'select'">
      <select :id="inputId" :value="modelValue ?? ''" :disabled="disabled" @change="emitString">
        <option value="">请选择</option>
        <option v-for="option in field.options" :key="option.value" :value="option.value">
          {{ option.label }}
        </option>
      </select>
    </template>

    <template v-else-if="field.type === 'multiselect'">
      <label v-for="option in field.options" :key="option.value" class="admin-checkbox">
        <input
          type="checkbox"
          :value="option.value"
          :checked="Array.isArray(modelValue) && modelValue.includes(option.value)"
          :disabled="disabled"
          @change="toggleMulti(option.value, $event.target.checked)"
        />
        <span>{{ option.label }}</span>
      </label>
    </template>

    <template v-else-if="field.type === 'string-list'">
      <input
        :id="inputId"
        type="text"
        :value="listText"
        :disabled="disabled"
        :placeholder="field.itemPlaceholder || '用逗号分隔'"
        @input="emitList"
      />
      <p class="admin-hint">用逗号分隔多个值。</p>
    </template>

    <template v-else-if="field.type === 'url'">
      <input :id="inputId" type="url" :value="modelValue ?? ''" :disabled="disabled" @input="emitString" />
    </template>

    <template v-else>
      <input :id="inputId" type="text" :value="modelValue ?? ''" :disabled="disabled" @input="emitString" />
    </template>

    <p v-if="error" class="admin-field-error">{{ error }}</p>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  field: { type: Object, required: true },
  modelValue: { default: null },
  secretConfigured: { type: Boolean, default: false },
  disabled: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['update:modelValue'])

const inputId = computed(() => `field-${props.field.key}`)

const listText = computed(() => {
  return Array.isArray(props.modelValue) ? props.modelValue.join(', ') : ''
})

// 输入控件统一通过 update:modelValue 回传；数字空值回传 null，由后端按必填规则处理。
function emitString(event) {
  emit('update:modelValue', event.target.value)
}

function emitNumber(event) {
  const value = event.target.value
  emit('update:modelValue', value === '' ? null : Number(value))
}

function emitBoolean(event) {
  emit('update:modelValue', event.target.checked)
}

// 多选：保持数组顺序稳定，勾选/取消只增删当前值。
function toggleMulti(value, checked) {
  const current = Array.isArray(props.modelValue) ? [...props.modelValue] : []
  const next = checked
    ? [...current.filter((item) => item !== value), value]
    : current.filter((item) => item !== value)
  emit('update:modelValue', next)
}

// string-list 用逗号分隔输入，提交时转为字符串数组。
function emitList(event) {
  const values = event.target.value
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
  emit('update:modelValue', values)
}
</script>
