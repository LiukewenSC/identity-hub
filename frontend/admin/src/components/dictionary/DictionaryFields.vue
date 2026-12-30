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
          <template v-if="hasMaskEcho(item) && fieldMode(item) === 'echo'">
            <div class="mask-echo">
              <div class="mask-echo-main">
                <span class="mask-echo-value">{{ echoValues[item.code] }}</span>
                <div class="mask-echo-actions">
                  <el-button link type="primary" size="small" @click="startMaskEditing(item)">
                    重新填写
                  </el-button>
                  <el-button link type="danger" size="small" @click="clearMaskValue(item)">
                    清除
                  </el-button>
                </div>
              </div>
              <span class="admin-hint">当前为脱敏展示，保持不变将保留原值</span>
            </div>
          </template>
          <template v-else-if="hasMaskEcho(item) && fieldMode(item) === 'cleared'">
            <div class="mask-echo mask-echo--cleared">
              <div class="mask-echo-main">
                <span class="mask-echo-hint">保存后将清除该字段（回退默认值或占位）</span>
                <div class="mask-echo-actions">
                  <el-button link type="primary" size="small" @click="restoreMaskEcho(item)">
                    撤销
                  </el-button>
                </div>
              </div>
            </div>
          </template>
          <template v-else>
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
            <div v-if="hasMaskEcho(item)" class="mask-edit-actions">
              <span class="admin-hint">输入新明文后保存将覆盖原值；留空保存将清除已存值</span>
              <el-button link type="primary" size="small" @click="restoreMaskEcho(item)">
                取消修改
              </el-button>
            </div>
          </template>
          <p v-if="!hasMaskEcho(item) && buildDefaultHint(item)" class="admin-hint">
            {{ buildDefaultHint(item) }}
          </p>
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
const echoValues = ref({})
const fieldStates = ref({})
const status = ref('loading')
let requestSeq = 0

function setStatus(nextStatus) {
  status.value = nextStatus
  emit('status-change', nextStatus)
}

function normalizedType(item) {
  return normalizeValueType(item?.valueType)
}

function hasMaskEcho(item) {
  return Boolean(
    item &&
      item.displayEncrypted &&
      Object.prototype.hasOwnProperty.call(echoValues.value, item.code)
  )
}

function fieldMode(item) {
  return fieldStates.value[item.code] || 'echo'
}

function initializeDraft() {
  const next = {}
  const echoes = {}
  const states = {}
  definitions.value.forEach((item) => {
    const raw = props.modelValue ? props.modelValue[item.code] : ''
    if (item.displayEncrypted && !isBlank(raw)) {
      echoes[item.code] = String(raw)
      states[item.code] = 'echo'
      next[item.code] = ''
      return
    }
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
  echoValues.value = echoes
  fieldStates.value = states
  setStatus('ready')
  emitValues()
  validateDraft()
}

function emitValues() {
  const payload = {}
  definitions.value.forEach((item) => {
    if (hasMaskEcho(item)) {
      const mode = fieldMode(item)
      if (mode === 'echo') {
        payload[item.code] = echoValues.value[item.code]
        return
      }
      if (mode === 'cleared') {
        payload[item.code] = ''
        return
      }
    }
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
    if (hasMaskEcho(item) && fieldMode(item) !== 'editing') {
      return
    }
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

function startMaskEditing(item) {
  if (!hasMaskEcho(item)) return
  fieldStates.value = {
    ...fieldStates.value,
    [item.code]: 'editing'
  }
  draft.value = {
    ...draft.value,
    [item.code]: ''
  }
  emitValues()
  validateDraft()
}

function restoreMaskEcho(item) {
  if (!hasMaskEcho(item)) return
  fieldStates.value = {
    ...fieldStates.value,
    [item.code]: 'echo'
  }
  draft.value = {
    ...draft.value,
    [item.code]: ''
  }
  emitValues()
  validateDraft()
}

function clearMaskValue(item) {
  if (!hasMaskEcho(item)) return
  fieldStates.value = {
    ...fieldStates.value,
    [item.code]: 'cleared'
  }
  draft.value = {
    ...draft.value,
    [item.code]: ''
  }
  emitValues()
  validateDraft()
}

async function loadDefinitions() {
  const seq = ++requestSeq
  definitions.value = []
  draft.value = {}
  errors.value = {}
  echoValues.value = {}
  fieldStates.value = {}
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
    echoValues.value = {}
    fieldStates.value = {}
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

.mask-echo {
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: 100%;
  min-width: 0;
}

.mask-echo-main {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  min-height: 32px;
}

.mask-echo-value {
  font-family: var(--admin-font-mono);
  font-size: 13px;
  color: var(--admin-text);
  word-break: break-all;
}

.mask-echo-actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.mask-echo-hint {
  font-size: 13px;
  color: var(--admin-text-secondary);
}

.mask-edit-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
  width: 100%;
  margin-top: 4px;
}
</style>
