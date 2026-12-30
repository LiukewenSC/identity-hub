<template>
  <div class="dictionary-fields">
    <div v-if="status === 'loading'" class="dictionary-fields-state">
      <el-icon class="is-loading"><Loading /></el-icon>
      <span>正在加载扩展字段定义…</span>
    </div>

    <div v-else-if="status === 'error'" class="dictionary-fields-state dictionary-fields-state--error">
      <span>扩展字段定义加载失败</span>
      <el-button link type="primary" size="small" @click="loadDefinitions">重试</el-button>
    </div>

    <template v-else>
      <template v-if="definitions.length">
        <el-form-item
          v-for="item in definitions"
          :key="item.id || item.code"
          :label="item.name || item.code"
          :error="errors[item.code]"
        >
          <template v-if="normalizedType(item) === VALUE_TYPES.TEXT">
            <el-input
              :model-value="draft[item.code] ?? ''"
              :placeholder="placeholderFor(item)"
              :maxlength="maxLengthFor(item)"
              @update:model-value="handleValueChange(item, $event)"
              @blur="handleBlur(item)"
            />
          </template>
          <template v-else-if="normalizedType(item) === VALUE_TYPES.NUMBER">
            <el-input
              :model-value="draft[item.code] ?? ''"
              inputmode="decimal"
              :placeholder="placeholderFor(item)"
              @update:model-value="handleValueChange(item, $event)"
              @blur="handleBlur(item)"
            />
          </template>
          <template v-else-if="normalizedType(item) === VALUE_TYPES.LIST">
            <el-select
              :model-value="draft[item.code] ?? ''"
              class="dictionary-field-control"
              clearable
              :placeholder="selectPlaceholderFor(item)"
              @update:model-value="handleValueChange(item, $event)"
            >
              <el-option
                v-for="option in listOptionsFor(item)"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </template>
          <template v-else-if="normalizedType(item) === VALUE_TYPES.BOOLEAN">
            <el-select
              :model-value="draft[item.code] ?? ''"
              class="dictionary-field-control"
              :placeholder="booleanEmptyLabel(item)"
              @update:model-value="handleValueChange(item, $event)"
            >
              <el-option :label="booleanEmptyLabel(item)" value="" />
              <el-option label="是" value="true" />
              <el-option label="否" value="false" />
            </el-select>
          </template>
          <p v-if="buildDefaultHint(item)" class="admin-hint">{{ buildDefaultHint(item) }}</p>
        </el-form-item>
      </template>
      <div v-else class="dictionary-fields-empty">暂无扩展字段</div>
    </template>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { Loading } from '@element-plus/icons-vue'
import { listDictionaryDefinitions } from '../../api.js'
import {
  VALUE_TYPES,
  buildDefaultHint,
  isBlank,
  isSameAsDefault,
  isValidDecimal,
  normalizeDecimal,
  normalizeOptions,
  normalizeValueType,
  validateDictValue
} from '../../utils/dictionary.js'

const props = defineProps({
  type: { type: String, required: true },
  modelValue: { type: Object, default: () => ({}) }
})

const emit = defineEmits(['update:modelValue', 'status-change', 'validity-change'])

const definitions = ref([])
const draft = ref({})
const errors = ref({})
const status = ref('loading')
let requestSeq = 0

function setStatus(nextStatus) {
  status.value = nextStatus
  emit('status-change', nextStatus)
}

function normalizedType(item) {
  return normalizeValueType(item?.valueType)
}

function initializeDraft() {
  const next = {}
  definitions.value.forEach((item) => {
    const raw = props.modelValue ? props.modelValue[item.code] : ''
    if (isBlank(raw) || isSameAsDefault(item, raw)) {
      next[item.code] = ''
      return
    }
    let value = String(raw)
    if (normalizedType(item) === VALUE_TYPES.NUMBER && isValidDecimal(value)) {
      value = normalizeDecimal(value)
    }
    next[item.code] = value
  })
  draft.value = next
  setStatus('ready')
  emitValues()
  validateDraft()
}

function emitValues() {
  const payload = {}
  definitions.value.forEach((item) => {
    const raw = draft.value[item.code]
    if (isBlank(raw)) {
      payload[item.code] = ''
      return
    }
    let value = String(raw)
    if (normalizedType(item) === VALUE_TYPES.NUMBER && isValidDecimal(value)) {
      value = normalizeDecimal(value)
    }
    payload[item.code] = isSameAsDefault(item, value) ? '' : value
  })
  emit('update:modelValue', payload)
}

function validateDraft() {
  const nextErrors = {}
  let valid = true
  definitions.value.forEach((item) => {
    const error = validateDictValue(item, draft.value[item.code] ?? '')
    if (error) {
      valid = false
      nextErrors[item.code] = error
    }
  })
  errors.value = nextErrors
  emit('validity-change', valid)
  return valid
}

async function loadDefinitions() {
  const seq = ++requestSeq
  definitions.value = []
  draft.value = {}
  errors.value = {}
  setStatus('loading')
  if (!props.type) {
    setStatus('ready')
    emit('update:modelValue', {})
    emit('validity-change', true)
    return
  }
  try {
    const response = await listDictionaryDefinitions({ type: props.type })
    if (seq !== requestSeq) return
    const list = response?.data?.data
    definitions.value = Array.isArray(list) ? list : []
    initializeDraft()
  } catch {
    if (seq !== requestSeq) return
    definitions.value = []
    draft.value = {}
    errors.value = {}
    setStatus('error')
    emit('validity-change', true)
  }
}

function handleValueChange(item, value) {
  const nextValue = value === null || value === undefined ? '' : String(value)
  draft.value = {
    ...draft.value,
    [item.code]: nextValue
  }
  emitValues()
  validateDraft()
}

function handleBlur(item) {
  const raw = draft.value[item.code]
  if (isBlank(raw)) return
  let value = String(raw)
  if (normalizedType(item) === VALUE_TYPES.NUMBER && isValidDecimal(value)) {
    value = normalizeDecimal(value)
  }
  if (isSameAsDefault(item, value)) {
    value = ''
  }
  if (value !== raw) {
    draft.value = {
      ...draft.value,
      [item.code]: value
    }
    emitValues()
    validateDraft()
  }
}

function maxLengthFor(item) {
  const maxLength = Number(item?.maxLength)
  return Number.isInteger(maxLength) && maxLength > 0 ? maxLength : undefined
}

function placeholderFor(item) {
  return buildDefaultHint(item) || `请输入${item.name || item.code}`
}

function selectPlaceholderFor(item) {
  return buildDefaultHint(item) || '请选择'
}

function booleanEmptyLabel(item) {
  const hint = buildDefaultHint(item)
  return hint ? `未设置（${hint}）` : '未设置'
}

function listOptionsFor(item) {
  const options = normalizeOptions(item.options)
  const current = draft.value[item.code]
  if (!isBlank(current) && !options.some((option) => option.value === String(current))) {
    return [...options, { value: String(current), label: `${current}（已失效）` }]
  }
  return options
}

watch(() => props.type, loadDefinitions)
onMounted(loadDefinitions)
</script>

<style scoped>
.dictionary-fields {
  min-width: 0;
}

.dictionary-fields-state {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding: 4px 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--admin-text-secondary);
}

.dictionary-fields-state--error {
  color: var(--admin-danger);
}

.dictionary-fields-empty {
  font-size: 12px;
  line-height: 1.5;
  color: var(--admin-text-tertiary);
}

.dictionary-field-control {
  width: 100%;
}
</style>
