/**
 * 数据字典前端规则：与后端保持四值类型、十进制字符串规范化/比较、选项标签与默认值等值语义一致。
 * 所有 NUMBER 比较和规范化都不经过 Number，避免大数与浮点精度丢失。
 */

export const VALUE_TYPES = Object.freeze({
  TEXT: 'TEXT',
  NUMBER: 'NUMBER',
  LIST: 'LIST',
  BOOLEAN: 'BOOLEAN'
})

export const VALUE_TYPE_OPTIONS = Object.freeze([
  { value: VALUE_TYPES.TEXT, label: '文本' },
  { value: VALUE_TYPES.NUMBER, label: '数字' },
  { value: VALUE_TYPES.LIST, label: '单选列表' },
  { value: VALUE_TYPES.BOOLEAN, label: '布尔' }
])

export const DICTIONARY_TYPE_OPTIONS = Object.freeze([
  { value: 'USER', label: '用户' },
  { value: 'DEPT', label: '部门' },
  { value: 'ROLE', label: '角色' }
])

const VALUE_TYPE_LABELS = VALUE_TYPE_OPTIONS.reduce((labels, item) => {
  labels[item.value] = item.label
  return labels
}, {})

const DICTIONARY_TYPE_LABELS = DICTIONARY_TYPE_OPTIONS.reduce((labels, item) => {
  labels[item.value] = item.label
  return labels
}, {})

const DECIMAL_PATTERN = /^-?\d+(\.\d+)?$/

export function isBlank(value) {
  return value === null || value === undefined || String(value).trim() === ''
}

export function valueTypeLabel(type) {
  const normalized = isBlank(type) ? VALUE_TYPES.TEXT : String(type).trim()
  return VALUE_TYPE_LABELS[normalized] || normalized
}

export function normalizeValueType(type) {
  return isBlank(type) ? VALUE_TYPES.TEXT : String(type).trim()
}

export function dictionaryTypeLabel(type) {
  const normalized = isBlank(type) ? '' : String(type).trim()
  return DICTIONARY_TYPE_LABELS[normalized] || normalized || '-'
}

export function isValidDecimal(value) {
  return typeof value === 'string' && DECIMAL_PATTERN.test(value)
}

export function normalizeDecimal(value) {
  if (!isValidDecimal(value)) {
    return null
  }
  const negative = value.startsWith('-')
  const unsigned = negative ? value.slice(1) : value
  const [rawInteger, rawFraction = ''] = unsigned.split('.')
  const integer = rawInteger.replace(/^0+(?=\d)/, '') || '0'
  const fraction = rawFraction.replace(/0+$/, '')
  if (integer === '0' && fraction === '') {
    return '0'
  }
  return `${negative ? '-' : ''}${integer}${fraction ? `.${fraction}` : ''}`
}

function splitDecimal(value) {
  const normalized = normalizeDecimal(value)
  if (normalized === null) {
    return null
  }
  const negative = normalized.startsWith('-')
  const unsigned = negative ? normalized.slice(1) : normalized
  const [integer, fraction = ''] = unsigned.split('.')
  return { negative, integer, fraction }
}

function compareAbsolute(left, right) {
  if (left.integer.length !== right.integer.length) {
    return left.integer.length > right.integer.length ? 1 : -1
  }
  if (left.integer !== right.integer) {
    return left.integer > right.integer ? 1 : -1
  }
  const maxFractionLength = Math.max(left.fraction.length, right.fraction.length)
  const leftFraction = left.fraction.padEnd(maxFractionLength, '0')
  const rightFraction = right.fraction.padEnd(maxFractionLength, '0')
  if (leftFraction === rightFraction) {
    return 0
  }
  return leftFraction > rightFraction ? 1 : -1
}

/**
 * 按十进制字符串比较两个合法数字，返回 -1 / 0 / 1，不经过 Number 转换。
 */
export function compareDecimal(left, right) {
  const leftParts = splitDecimal(left)
  const rightParts = splitDecimal(right)
  if (!leftParts || !rightParts) {
    return NaN
  }
  if (leftParts.negative !== rightParts.negative) {
    return leftParts.negative ? -1 : 1
  }
  const absoluteCompare = compareAbsolute(leftParts, rightParts)
  const result = leftParts.negative ? -absoluteCompare : absoluteCompare
  return result === 0 ? 0 : result
}

export function normalizeOptions(options) {
  if (!Array.isArray(options)) {
    return []
  }
  return options
    .filter((item) => item && typeof item === 'object')
    .map((item) => ({
      value: isBlank(item.value) ? '' : String(item.value).trim(),
      label: isBlank(item.label) ? '' : String(item.label).trim()
    }))
}

export function optionLabel(options, value) {
  if (isBlank(value)) {
    return '-'
  }
  const normalizedValue = String(value)
  const optionsList = Array.isArray(options) ? options : []
  const matched = optionsList.find((item) => item && String(item.value) === normalizedValue)
  if (!matched) {
    return normalizedValue
  }
  return isBlank(matched.label) ? normalizedValue : String(matched.label)
}

export function booleanLabel(value) {
  if (value === 'true' || value === true) {
    return '是'
  }
  if (value === 'false' || value === false) {
    return '否'
  }
  return isBlank(value) ? '-' : String(value)
}

export function formatLimit(definition) {
  if (!definition) {
    return '-'
  }
  const type = normalizeValueType(definition.valueType)
  if (type === VALUE_TYPES.TEXT) {
    return isBlank(definition.maxLength) ? '-' : `最多 ${definition.maxLength} 字`
  }
  if (type === VALUE_TYPES.NUMBER) {
    return isBlank(definition.maxValue) ? '-' : `≤ ${definition.maxValue}`
  }
  return '-'
}

export function formatValueDisplay(definition, value) {
  if (!definition || isBlank(value)) {
    return ''
  }
  const type = normalizeValueType(definition.valueType)
  const text = String(value)
  if (type === VALUE_TYPES.LIST) {
    return optionLabel(definition.options, text)
  }
  if (type === VALUE_TYPES.BOOLEAN) {
    return booleanLabel(text)
  }
  return text
}

export function formatDefaultDisplay(definition) {
  if (!definition || isBlank(definition.defaultValue)) {
    return '-'
  }
  return formatValueDisplay(definition, definition.defaultValue)
}

export function buildDefaultHint(definition) {
  if (!definition || isBlank(definition.defaultValue)) {
    return ''
  }
  const type = normalizeValueType(definition.valueType)
  if (type === VALUE_TYPES.LIST) {
    return `默认：${optionLabel(definition.options, definition.defaultValue)}`
  }
  if (type === VALUE_TYPES.BOOLEAN) {
    return `默认：${booleanLabel(definition.defaultValue)}`
  }
  return `默认：${definition.defaultValue}`
}

export function isSameAsDefault(definition, value) {
  if (!definition || isBlank(value) || isBlank(definition.defaultValue)) {
    return false
  }
  const type = normalizeValueType(definition.valueType)
  const left = String(value)
  const right = String(definition.defaultValue)
  if (type === VALUE_TYPES.NUMBER && isValidDecimal(left) && isValidDecimal(right)) {
    return normalizeDecimal(left) === normalizeDecimal(right)
  }
  return left === right
}

export function validateDictValue(definition, value) {
  if (!definition || isBlank(value)) {
    return ''
  }
  const type = normalizeValueType(definition.valueType)
  const text = String(value)
  if (type === VALUE_TYPES.TEXT) {
    if (!isBlank(definition.maxLength) && text.length > Number(definition.maxLength)) {
      return `最多输入 ${definition.maxLength} 个字符`
    }
    return ''
  }
  if (type === VALUE_TYPES.NUMBER) {
    if (!isValidDecimal(text)) {
      return '请输入合法的十进制数字'
    }
    if (!isBlank(definition.maxValue) && isValidDecimal(String(definition.maxValue))) {
      if (compareDecimal(text, String(definition.maxValue)) > 0) {
        return `不能超过最大值 ${definition.maxValue}`
      }
    }
    return ''
  }
  if (type === VALUE_TYPES.LIST) {
    const optionsList = Array.isArray(definition.options) ? definition.options : []
    const matched = optionsList.some((item) => item && String(item.value) === text)
    return matched ? '' : '该选项已失效，请重新选择或清空'
  }
  if (type === VALUE_TYPES.BOOLEAN) {
    return text === 'true' || text === 'false' ? '' : '布尔值无效'
  }
  return ''
}
