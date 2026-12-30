<template>
  <div>
    <AdminPageHeader
      title="数据字典"
      description="维护用户、部门、角色的扩展字段定义；字段值请在对应对象的新增或编辑中填写"
    >
      <template #actions>
        <el-button :loading="loading" @click="fetchDictionaries">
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

    <div class="admin-card admin-table-card dictionary-page">
      <div class="dictionary-tab-bar">
        <el-tabs
          v-model="pageQuery.type"
          class="dictionary-type-tabs"
          @tab-change="handleTypeTabChange"
        >
          <el-tab-pane
            v-for="item in typeOptions"
            :key="item.value"
            :label="item.label"
            :name="item.value"
          />
        </el-tabs>
      </div>

      <div class="dictionary-tab-panel">
        <div class="dictionary-tab-toolbar">
          <span class="dictionary-tab-summary">
            当前：{{ dictionaryTypeLabel(pageQuery.type) }}字典 · 共 {{ pageQuery.total }} 条
          </span>
          <el-button
            v-if="hasOperation('data-dictionary', 'create')"
            type="primary"
            @click="openAddDialog"
          >
            <el-icon><Plus /></el-icon>
            <span>新增字典</span>
          </el-button>
        </div>

        <el-table
          v-loading="loading"
          :data="rows"
          row-key="id"
          :empty-text="loading ? '加载中…' : '暂无字典定义'"
          style="width: 100%"
        >
          <el-table-column label="字典编码" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="dictionary-code">{{ row.code || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="名称" min-width="120" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ row.name || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="值类型" width="110">
            <template #default="{ row }">
              <el-tag size="small" type="info" effect="plain" round>
                {{ valueTypeLabel(row.valueType) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="大小限制" width="120" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ formatLimit(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="存储加密" width="100">
            <template #default="{ row }">
              <el-tag
                size="small"
                :type="row.storageEncrypted ? 'primary' : 'info'"
                effect="plain"
                round
              >
                {{ row.storageEncrypted ? '加密' : '不加密' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="展示加密" min-width="140" show-overflow-tooltip>
            <template #default="{ row }">
              <el-tag
                size="small"
                :type="row.displayEncrypted ? 'primary' : 'info'"
                effect="plain"
                round
              >
                {{ formatMaskConfig(row) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="默认值" min-width="130" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ formatDefaultDisplay(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="备注" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">
              <span>{{ row.remark || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">
              <span class="admin-secondary-text">{{ formatDateTime(row.createdAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="修改时间" width="170">
            <template #default="{ row }">
              <span class="admin-secondary-text">{{ formatDateTime(row.updatedAt) }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-if="hasOperation('data-dictionary', 'update') || hasOperation('data-dictionary', 'delete')"
            label="操作"
            width="150"
            fixed="right"
            align="right"
          >
            <template #default="{ row }">
              <div class="admin-actions">
                <el-button
                  v-if="hasOperation('data-dictionary', 'update')"
                  link
                  type="primary"
                  size="small"
                  @click="openEditDialog(row)"
                >
                  编辑
                </el-button>
                <el-button
                  v-if="hasOperation('data-dictionary', 'delete')"
                  link
                  type="danger"
                  size="small"
                  @click="handleDelete(row)"
                >
                  删除
                </el-button>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div class="admin-card-foot dictionary-pagination">
          <el-pagination
            background
            layout="total, sizes, prev, pager, next, jumper"
            :current-page="pageQuery.page"
            :page-size="pageQuery.size"
            :page-sizes="[10, 20, 30, 50, 100]"
            :total="pageQuery.total"
            @size-change="handleSizeChange"
            @current-change="handleCurrentPageChange"
          />
        </div>
      </div>
    </div>

    <el-dialog
      v-model="addVisible"
      :title="addDialogTitle"
      width="min(640px, 94vw)"
      :close-on-click-modal="false"
      append-to-body
    >
      <el-alert
        v-if="addError"
        class="dictionary-dialog-alert"
        :title="addError"
        type="error"
        :closable="false"
        show-icon
      />
      <el-form label-width="110px" @submit.prevent>
        <el-form-item label="字典编码" required :error="addErrors.code">
          <el-input
            v-model="addForm.code"
            placeholder="请输入字典编码，例如 employee_no"
            maxlength="64"
          />
        </el-form-item>
        <el-form-item label="名称" required :error="addErrors.name">
          <el-input v-model="addForm.name" placeholder="请输入字典名称" maxlength="128" />
        </el-form-item>
        <el-form-item label="值类型" required>
          <el-select
            v-model="addForm.valueType"
            class="dictionary-field-control"
            placeholder="请选择值类型"
            @change="handleAddValueTypeChange"
          >
            <el-option
              v-for="item in valueTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>

        <el-form-item
          v-if="addForm.valueType === 'TEXT'"
          label="最大明文长度"
          required
          :error="addErrors.maxLength"
        >
          <el-input
            v-model="addForm.maxLength"
            inputmode="numeric"
            placeholder="请输入正整数，例如 64"
          />
          <p class="admin-hint">限制保存前的明文字符个数，落库密文长度不计入此限制。</p>
        </el-form-item>

        <el-form-item
          v-else-if="addForm.valueType === 'NUMBER'"
          label="最大十进制值"
          required
          :error="addErrors.maxValue"
        >
          <el-input
            v-model="addForm.maxValue"
            inputmode="decimal"
            placeholder="请输入十进制数，例如 100 或 99.5"
          />
          <p class="admin-hint">允许负数和小数，保存值必须小于等于此上限。</p>
        </el-form-item>

        <el-form-item
          v-else-if="addForm.valueType === 'LIST'"
          label="列表选项"
          required
          :error="addErrors.options"
        >
          <div class="option-editor">
            <div v-for="(option, index) in addForm.options" :key="option._key" class="option-row">
              <div class="option-fields">
                <el-input
                  v-model="option.value"
                  placeholder="选项值，如 HIGH"
                  maxlength="64"
                />
                <el-input
                  v-model="option.label"
                  placeholder="显示标签，如 高级"
                  maxlength="100"
                />
              </div>
              <div class="option-actions">
                <el-button
                  link
                  type="primary"
                  size="small"
                  :disabled="index === 0"
                  @click="moveOption(addForm.options, index, -1)"
                >
                  上移
                </el-button>
                <el-button
                  link
                  type="primary"
                  size="small"
                  :disabled="index === addForm.options.length - 1"
                  @click="moveOption(addForm.options, index, 1)"
                >
                  下移
                </el-button>
                <el-button
                  link
                  type="danger"
                  size="small"
                  @click="removeOption(addForm.options, index)"
                >
                  删除
                </el-button>
              </div>
            </div>
            <el-button link type="primary" size="small" @click="appendOption(addForm.options)">
              添加选项
            </el-button>
            <p class="admin-hint">按列表顺序展示；选项值与标签必填，且选项值不可重复。</p>
          </div>
        </el-form-item>

        <el-form-item label="存储加密">
          <div class="encrypt-field">
            <el-switch v-model="addForm.storageEncrypted" />
            <span class="admin-hint">开启后字典值与默认值加密落库，读取时解密</span>
          </div>
        </el-form-item>

        <template v-if="addCanDisplayEncrypt">
          <el-form-item label="展示加密">
            <div class="encrypt-field">
              <el-switch v-model="addForm.displayEncrypted" />
              <span class="admin-hint">开启后普通读取返回脱敏值，不改变落库加密</span>
            </div>
          </el-form-item>
          <el-form-item
            v-if="addForm.displayEncrypted"
            label="脱敏规则"
            required
            :error="addErrors.maskConfig"
          >
            <div class="mask-editor">
              <el-select
                v-model="addForm.maskType"
                class="dictionary-field-control"
                placeholder="请选择脱敏规则"
                @change="handleAddMaskTypeChange"
              >
                <el-option
                  v-for="item in maskRuleOptions"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
              <div v-if="isCustomMaskType(addForm.maskType)" class="mask-custom-row">
                <div class="mask-custom-field">
                  <span class="mask-custom-label">保留首字符数</span>
                  <el-input v-model="addForm.maskPrefix" inputmode="numeric" placeholder="例如 1" />
                </div>
                <div class="mask-custom-field">
                  <span class="mask-custom-label">保留尾字符数</span>
                  <el-input v-model="addForm.maskSuffix" inputmode="numeric" placeholder="例如 2" />
                </div>
              </div>
              <p class="admin-hint">
                <template v-if="isCustomMaskType(addForm.maskType)">
                  自定义规则要求首尾保留位数均为非负整数，且两者之和大于 0。
                </template>
                <template v-else>仅用户字典的文本与数字类型支持展示加密。</template>
              </p>
            </div>
          </el-form-item>
        </template>

        <el-form-item label="默认值" :error="addErrors.defaultValue">
          <template v-if="addForm.valueType === 'TEXT'">
            <el-input v-model="addForm.defaultValue" placeholder="选填，不设置默认值请留空" />
          </template>
          <template v-else-if="addForm.valueType === 'NUMBER'">
            <el-input
              v-model="addForm.defaultValue"
              inputmode="decimal"
              placeholder="选填，例如 10 或 9.5"
            />
          </template>
          <template v-else-if="addForm.valueType === 'LIST'">
            <el-select
              v-model="addForm.defaultValue"
              class="dictionary-field-control"
              clearable
              placeholder="不设置默认值"
              :disabled="defaultOptionsFor(addForm.options).length === 0"
            >
              <el-option
                v-for="option in defaultOptionsFor(addForm.options)"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </template>
          <template v-else>
            <el-select v-model="addForm.defaultValue" class="dictionary-field-control">
              <el-option label="未设置" value="" />
              <el-option label="是" value="true" />
              <el-option label="否" value="false" />
            </el-select>
          </template>
        </el-form-item>

        <el-form-item label="备注">
          <el-input
            v-model="addForm.remark"
            type="textarea"
            :rows="3"
            placeholder="选填"
            maxlength="255"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" :loading="addSaving" @click="submitAdd">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="editVisible"
      title="编辑字典定义"
      width="min(640px, 94vw)"
      :close-on-click-modal="false"
      append-to-body
    >
      <el-alert
        v-if="editError"
        class="dictionary-dialog-alert"
        :title="editError"
        type="error"
        :closable="false"
        show-icon
      />
      <el-form label-width="110px" @submit.prevent>
        <el-form-item label="字典类型">
          <el-input :model-value="dictionaryTypeLabel(editForm.type)" disabled />
        </el-form-item>
        <el-form-item label="字典编码">
          <el-input :model-value="editForm.code || '-'" disabled />
        </el-form-item>
        <el-form-item label="名称" required :error="editErrors.name">
          <el-input v-model="editForm.name" placeholder="请输入字典名称" maxlength="128" />
        </el-form-item>
        <el-form-item label="值类型">
          <el-input :model-value="valueTypeLabel(editForm.valueType)" disabled />
        </el-form-item>

        <el-form-item
          v-if="editForm.valueType === 'TEXT'"
          label="最大明文长度"
          required
          :error="editErrors.maxLength"
        >
          <el-input
            v-model="editForm.maxLength"
            inputmode="numeric"
            placeholder="请输入正整数，例如 64"
          />
          <p class="admin-hint">修改只影响后续保存，不会回查或清理已存值。</p>
        </el-form-item>

        <el-form-item
          v-else-if="editForm.valueType === 'NUMBER'"
          label="最大十进制值"
          required
          :error="editErrors.maxValue"
        >
          <el-input
            v-model="editForm.maxValue"
            inputmode="decimal"
            placeholder="请输入十进制数，例如 100 或 99.5"
          />
          <p class="admin-hint">修改只影响后续保存，不会回查或清理已存值。</p>
        </el-form-item>

        <el-form-item
          v-else-if="editForm.valueType === 'LIST'"
          label="列表选项"
          required
          :error="editErrors.options"
        >
          <div class="option-editor">
            <div v-for="(option, index) in editForm.options" :key="option._key" class="option-row">
              <div class="option-fields">
                <el-input
                  v-model="option.value"
                  placeholder="选项值，如 HIGH"
                  maxlength="64"
                />
                <el-input
                  v-model="option.label"
                  placeholder="显示标签，如 高级"
                  maxlength="100"
                />
              </div>
              <div class="option-actions">
                <el-button
                  link
                  type="primary"
                  size="small"
                  :disabled="index === 0"
                  @click="moveOption(editForm.options, index, -1)"
                >
                  上移
                </el-button>
                <el-button
                  link
                  type="primary"
                  size="small"
                  :disabled="index === editForm.options.length - 1"
                  @click="moveOption(editForm.options, index, 1)"
                >
                  下移
                </el-button>
                <el-button
                  link
                  type="danger"
                  size="small"
                  @click="removeOption(editForm.options, index)"
                >
                  删除
                </el-button>
              </div>
            </div>
            <el-button link type="primary" size="small" @click="appendOption(editForm.options)">
              添加选项
            </el-button>
            <p class="admin-hint">移除已被使用的旧选项后，已存值仍可读取，但下次保存会被拒绝。</p>
          </div>
        </el-form-item>

        <el-form-item label="存储加密">
          <el-input :model-value="editForm.storageEncrypted ? '加密' : '不加密'" disabled />
        </el-form-item>

        <template v-if="editCanDisplayEncrypt">
          <el-form-item label="展示加密">
            <div class="encrypt-field">
              <el-switch v-model="editForm.displayEncrypted" />
              <span class="admin-hint">可随时开关，立即影响后续读取的展示形态</span>
            </div>
          </el-form-item>
          <el-form-item
            v-if="editForm.displayEncrypted"
            label="脱敏规则"
            required
            :error="editErrors.maskConfig"
          >
            <div class="mask-editor">
              <el-select
                v-model="editForm.maskType"
                class="dictionary-field-control"
                placeholder="请选择脱敏规则"
                @change="handleEditMaskTypeChange"
              >
                <el-option
                  v-for="item in editMaskRuleOptions"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
              <div v-if="isCustomMaskType(editForm.maskType)" class="mask-custom-row">
                <div class="mask-custom-field">
                  <span class="mask-custom-label">保留首字符数</span>
                  <el-input
                    v-model="editForm.maskPrefix"
                    inputmode="numeric"
                    placeholder="例如 1"
                  />
                </div>
                <div class="mask-custom-field">
                  <span class="mask-custom-label">保留尾字符数</span>
                  <el-input
                    v-model="editForm.maskSuffix"
                    inputmode="numeric"
                    placeholder="例如 2"
                  />
                </div>
              </div>
              <p class="admin-hint">
                <template v-if="isCustomMaskType(editForm.maskType)">
                  自定义规则要求首尾保留位数均为非负整数，且两者之和大于 0。
                </template>
                <template v-else>修改规则后，详情读取将按新规则脱敏展示。</template>
              </p>
            </div>
          </el-form-item>
        </template>
        <el-form-item v-else label="展示加密">
          <div class="display-unsupported">
            <el-input :model-value="editForm.displayEncrypted ? '已开启' : '不支持'" disabled />
            <p class="admin-hint">仅“用户”类型的文本、数字字典支持展示加密。</p>
          </div>
        </el-form-item>

        <el-form-item label="默认值" :error="editErrors.defaultValue">
          <template v-if="editForm.valueType === 'TEXT'">
            <el-input v-model="editForm.defaultValue" placeholder="选填，不设置默认值请留空" />
          </template>
          <template v-else-if="editForm.valueType === 'NUMBER'">
            <el-input
              v-model="editForm.defaultValue"
              inputmode="decimal"
              placeholder="选填，例如 10 或 9.5"
            />
          </template>
          <template v-else-if="editForm.valueType === 'LIST'">
            <el-select
              v-model="editForm.defaultValue"
              class="dictionary-field-control"
              clearable
              placeholder="不设置默认值"
              :disabled="defaultOptionsFor(editForm.options).length === 0"
            >
              <el-option
                v-for="option in defaultOptionsFor(editForm.options)"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </template>
          <template v-else>
            <el-select v-model="editForm.defaultValue" class="dictionary-field-control">
              <el-option label="未设置" value="" />
              <el-option label="是" value="true" />
              <el-option label="否" value="false" />
            </el-select>
          </template>
        </el-form-item>

        <el-form-item label="备注">
          <el-input
            v-model="editForm.remark"
            type="textarea"
            :rows="3"
            placeholder="选填"
            maxlength="255"
          />
        </el-form-item>
        <p class="admin-hint edit-hint">
          类型、字典编码、值类型与存储加密建档后不可修改；展示加密可随时开关并立即影响后续读取的展示形态，其余配置修改只影响后续保存。
        </p>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSaving" @click="submitEdit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh } from '@element-plus/icons-vue'
import AdminPageHeader from '../components/layout/AdminPageHeader.vue'
import { hasOperation } from '../permissions.js'
import {
  createDictionaryDefinition,
  deleteDictionaryDefinition,
  errorMessage,
  pageDictionaryDefinitions,
  updateDictionaryDefinition
} from '../api.js'
import {
  DICTIONARY_TYPE_OPTIONS,
  MASK_RULE_OPTIONS,
  MASK_RULE_TYPES,
  VALUE_TYPES,
  VALUE_TYPE_OPTIONS,
  compareDecimal,
  dictionaryTypeLabel,
  formatDefaultDisplay,
  formatLimit,
  formatMaskConfig,
  isBlank,
  isDisplayEncryptionAllowed,
  isValidDecimal,
  maskRuleLabel,
  normalizeDecimal,
  normalizeMaskConfig,
  normalizeValueType,
  validateMaskConfig,
  valueTypeLabel
} from '../utils/dictionary.js'

const typeOptions = DICTIONARY_TYPE_OPTIONS
const valueTypeOptions = VALUE_TYPE_OPTIONS
const maskRuleOptions = MASK_RULE_OPTIONS

const loading = ref(false)
const error = ref('')
const rows = ref([])
const pageQuery = reactive({
  page: 1,
  size: 10,
  type: 'USER',
  total: 0
})

const addVisible = ref(false)
const addSaving = ref(false)
const addError = ref('')
const addForm = ref(emptyAddForm())
const addErrors = ref(emptyErrors())

const editVisible = ref(false)
const editSaving = ref(false)
const editError = ref('')
const editForm = ref(emptyEditForm())
const editErrors = ref(emptyErrors())

const addDialogTitle = computed(
  () => `新增${dictionaryTypeLabel(addForm.value.type || pageQuery.type)}字典`
)

const addCanDisplayEncrypt = computed(() =>
  isDisplayEncryptionAllowed(addForm.value.type || pageQuery.type, addForm.value.valueType)
)

const editCanDisplayEncrypt = computed(() =>
  isDisplayEncryptionAllowed(editForm.value.type, editForm.value.valueType)
)

const editMaskRuleOptions = computed(() => {
  const options = MASK_RULE_OPTIONS.slice()
  const currentType = isBlank(editForm.value.maskType)
    ? ''
    : String(editForm.value.maskType).trim()
  if (
    currentType &&
    !options.some((item) => item.value.toUpperCase() === currentType.toUpperCase())
  ) {
    options.push({ value: currentType, label: maskRuleLabel(currentType) })
  }
  return options
})

let optionKeySeed = 0

function createOptionRow(source = {}) {
  optionKeySeed += 1
  return {
    _key: optionKeySeed,
    value: source.value === null || source.value === undefined ? '' : String(source.value),
    label: source.label === null || source.label === undefined ? '' : String(source.label)
  }
}

function emptyErrors() {
  return {
    code: '',
    name: '',
    maxLength: '',
    maxValue: '',
    options: '',
    defaultValue: '',
    maskConfig: ''
  }
}

function emptyAddForm(type = 'USER') {
  return {
    type,
    code: '',
    name: '',
    valueType: VALUE_TYPES.TEXT,
    maxLength: '',
    maxValue: '',
    options: [],
    storageEncrypted: false,
    displayEncrypted: false,
    maskType: '',
    maskPrefix: '',
    maskSuffix: '',
    defaultValue: '',
    remark: ''
  }
}

function emptyEditForm() {
  return {
    id: '',
    type: '',
    code: '',
    name: '',
    valueType: VALUE_TYPES.TEXT,
    maxLength: '',
    maxValue: '',
    options: [],
    storageEncrypted: false,
    displayEncrypted: false,
    maskType: '',
    maskPrefix: '',
    maskSuffix: '',
    defaultValue: '',
    remark: ''
  }
}

function isAuthError(requestError) {
  const status = requestError?.response?.status
  return status === 401 || status === 503
}

function formatDateTime(value) {
  if (value === null || value === undefined) return '-'
  return new Date(Number(value)).toLocaleString('zh-CN', { hour12: false })
}

function normalizeOptionRows(options) {
  if (!Array.isArray(options)) return []
  return options.map((option) => ({
    value: isBlank(option.value) ? '' : String(option.value).trim(),
    label: isBlank(option.label) ? '' : String(option.label).trim()
  }))
}

function isCustomMaskType(type) {
  return String(type || '').trim().toUpperCase() === MASK_RULE_TYPES.CUSTOM
}

function handleAddMaskTypeChange(type) {
  addForm.value.maskType = type
  if (!isCustomMaskType(type)) {
    addForm.value.maskPrefix = ''
    addForm.value.maskSuffix = ''
  }
  addErrors.value.maskConfig = ''
}

function handleEditMaskTypeChange(type) {
  editForm.value.maskType = type
  if (!isCustomMaskType(type)) {
    editForm.value.maskPrefix = ''
    editForm.value.maskSuffix = ''
  }
  editErrors.value.maskConfig = ''
}

function isPositiveIntegerText(value) {
  const text = String(value === null || value === undefined ? '' : value).trim()
  if (!/^[1-9]\d*$/.test(text)) {
    return false
  }
  const number = Number(text)
  return Number.isSafeInteger(number) && number <= 2147483647
}

function defaultOptionsFor(options) {
  const rows = normalizeOptionRows(options)
  const seen = new Set()
  const result = []
  rows.forEach((option) => {
    if (!option.value || seen.has(option.value)) return
    seen.add(option.value)
    result.push({
      value: option.value,
      label: option.label || option.value
    })
  })
  return result
}

function validateDefinitionForm(form, errors, isAdd, canDisplayEncrypt) {
  Object.assign(errors, emptyErrors())
  if (isAdd) {
    const code = String(form.code || '').trim()
    if (!code) {
      errors.code = '请输入字典编码'
    } else if (!/^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,62}[A-Za-z0-9])?$/.test(code)) {
      errors.code = '字典编码格式不合法（最长 64 位，不能含冒号）'
    }
  }
  const name = String(form.name || '').trim()
  if (!name) {
    errors.name = '请输入字典名称'
  } else if (name.length > 128) {
    errors.name = '名称不能超过 128 个字符'
  }
  if (canDisplayEncrypt && form.displayEncrypted) {
    errors.maskConfig = validateMaskConfig({
      type: form.maskType,
      prefix: form.maskPrefix,
      suffix: form.maskSuffix
    })
  }
  const valueType = normalizeValueType(form.valueType)
  const rawDefault =
    form.defaultValue === null || form.defaultValue === undefined ? '' : String(form.defaultValue)

  if (valueType === VALUE_TYPES.TEXT) {
    if (!isPositiveIntegerText(form.maxLength)) {
      errors.maxLength = '最大明文长度必须为正整数'
    } else if (!isBlank(rawDefault) && rawDefault.length > Number(String(form.maxLength).trim())) {
      errors.defaultValue = `默认值不能超过 ${String(form.maxLength).trim()} 个字符`
    }
  } else if (valueType === VALUE_TYPES.NUMBER) {
    const maxRaw = String(
      form.maxValue === null || form.maxValue === undefined ? '' : form.maxValue
    ).trim()
    if (!isValidDecimal(maxRaw)) {
      errors.maxValue = '最大十进制值必须为合法数字'
    } else {
      const maxValue = normalizeDecimal(maxRaw)
      if (!isBlank(rawDefault)) {
        const defaultRaw = rawDefault.trim()
        if (!isValidDecimal(defaultRaw)) {
          errors.defaultValue = '默认值必须为合法数字'
        } else if (compareDecimal(defaultRaw, maxValue) > 0) {
          errors.defaultValue = `默认值不能超过最大值 ${maxValue}`
        }
      }
    }
  } else if (valueType === VALUE_TYPES.LIST) {
    const options = normalizeOptionRows(form.options)
    if (options.length === 0) {
      errors.options = '请至少添加一个选项'
    } else {
      const seen = new Set()
      for (const option of options) {
        if (!option.value) {
          errors.options = '列表选项值不能为空'
          break
        }
        if (!option.label) {
          errors.options = '列表选项标签不能为空'
          break
        }
        if (seen.has(option.value)) {
          errors.options = `列表选项值不能重复：${option.value}`
          break
        }
        seen.add(option.value)
      }
      if (!errors.options && !isBlank(rawDefault)) {
        const defaultRaw = rawDefault.trim()
        if (!options.some((option) => option.value === defaultRaw)) {
          errors.defaultValue = '默认值必须仍为有效选项'
        }
      }
    }
  } else if (valueType === VALUE_TYPES.BOOLEAN) {
    if (!isBlank(rawDefault) && rawDefault !== 'true' && rawDefault !== 'false') {
      errors.defaultValue = '默认值只能为 true 或 false'
    }
  }
  return !Object.values(errors).some((message) => Boolean(message))
}

function buildDefaultPayload(form) {
  const valueType = normalizeValueType(form.valueType)
  const raw =
    form.defaultValue === null || form.defaultValue === undefined ? '' : String(form.defaultValue)
  if (isBlank(raw)) {
    return ''
  }
  if (valueType === VALUE_TYPES.NUMBER) {
    return normalizeDecimal(raw.trim()) || ''
  }
  if (valueType === VALUE_TYPES.LIST || valueType === VALUE_TYPES.BOOLEAN) {
    return raw.trim()
  }
  return raw
}

function buildMaskConfigPayload(form, displayEncrypted) {
  if (!displayEncrypted) {
    return null
  }
  const config = normalizeMaskConfig({
    type: form.maskType,
    prefix: form.maskPrefix,
    suffix: form.maskSuffix
  })
  if (!config) {
    return null
  }
  const payload = { type: config.type }
  if (config.prefix !== null) {
    payload.prefix = config.prefix
  }
  if (config.suffix !== null) {
    payload.suffix = config.suffix
  }
  return payload
}

function buildPayload(form, isEdit, canDisplayEncrypt) {
  const valueType = normalizeValueType(form.valueType)
  const displayEncrypted = Boolean(canDisplayEncrypt && form.displayEncrypted)
  const maskConfig = buildMaskConfigPayload(form, displayEncrypted)
  const payload = isEdit
    ? {
        name: String(form.name || '').trim(),
        remark: form.remark === null || form.remark === undefined ? '' : String(form.remark),
        displayEncrypted,
        maskConfig,
        defaultValue: buildDefaultPayload(form)
      }
    : {
        type: String(form.type || pageQuery.type || 'USER').trim(),
        code: String(form.code || '').trim(),
        name: String(form.name || '').trim(),
        valueType,
        storageEncrypted: Boolean(form.storageEncrypted),
        displayEncrypted,
        maskConfig,
        remark: form.remark === null || form.remark === undefined ? '' : String(form.remark),
        defaultValue: buildDefaultPayload(form)
      }
  if (valueType === VALUE_TYPES.TEXT) {
    payload.maxLength = Number(String(form.maxLength).trim())
  } else if (valueType === VALUE_TYPES.NUMBER) {
    payload.maxValue = normalizeDecimal(String(form.maxValue).trim())
  } else if (valueType === VALUE_TYPES.LIST) {
    payload.options = normalizeOptionRows(form.options).map((option) => ({
      value: option.value,
      label: option.label
    }))
  }
  return payload
}

async function fetchDictionaries() {
  loading.value = true
  error.value = ''
  try {
    const type = String(pageQuery.type || 'USER').trim()
    const response = await pageDictionaryDefinitions({
      page: pageQuery.page,
      size: pageQuery.size,
      type
    })
    const data = response.data?.data || {}
    rows.value = data.items || []
    pageQuery.total = data.total || 0
  } catch (requestError) {
    rows.value = []
    pageQuery.total = 0
    if (!isAuthError(requestError)) {
      error.value = errorMessage(requestError)
    }
  } finally {
    loading.value = false
  }
}

function handleTypeTabChange(type) {
  pageQuery.type = type || 'USER'
  pageQuery.page = 1
  fetchDictionaries()
}

function handleSizeChange(size) {
  pageQuery.size = size
  pageQuery.page = 1
  fetchDictionaries()
}

function handleCurrentPageChange(page) {
  pageQuery.page = page
  fetchDictionaries()
}

function openAddDialog() {
  addForm.value = emptyAddForm(pageQuery.type || 'USER')
  addErrors.value = emptyErrors()
  addError.value = ''
  addSaving.value = false
  addVisible.value = true
}

function handleAddValueTypeChange(valueType) {
  addForm.value.valueType = valueType
  addForm.value.maxLength = ''
  addForm.value.maxValue = ''
  addForm.value.options = valueType === VALUE_TYPES.LIST ? [createOptionRow()] : []
  addForm.value.defaultValue = ''
  if (!isDisplayEncryptionAllowed(addForm.value.type || pageQuery.type, valueType)) {
    addForm.value.displayEncrypted = false
    addForm.value.maskType = ''
    addForm.value.maskPrefix = ''
    addForm.value.maskSuffix = ''
  }
  addErrors.value = emptyErrors()
}

function appendOption(options) {
  options.push(createOptionRow())
}

function removeOption(options, index) {
  options.splice(index, 1)
}

function moveOption(options, index, delta) {
  const target = index + delta
  if (target < 0 || target >= options.length) return
  const current = options[index]
  options.splice(index, 1, options[target])
  options.splice(target, 1, current)
}

async function submitAdd() {
  if (addSaving.value) return
  const errors = emptyErrors()
  if (!validateDefinitionForm(addForm.value, errors, true, addCanDisplayEncrypt.value)) {
    addErrors.value = { ...errors }
    return
  }
  addErrors.value = { ...errors }
  addError.value = ''
  addSaving.value = true
  try {
    await createDictionaryDefinition(buildPayload(addForm.value, false, addCanDisplayEncrypt.value))
    ElMessage.success('新增成功')
    addVisible.value = false
    await fetchDictionaries()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      addError.value = errorMessage(requestError)
    }
  } finally {
    addSaving.value = false
  }
}

function openEditDialog(row) {
  const valueType = normalizeValueType(row.valueType)
  const options = Array.isArray(row.options) ? row.options.map((option) => createOptionRow(option)) : []
  const maskConfig =
    row.maskConfig && typeof row.maskConfig === 'object' ? row.maskConfig : null
  const maskType =
    maskConfig && !isBlank(maskConfig.type) ? String(maskConfig.type).trim() : ''
  editForm.value = {
    id: row.id,
    type: row.type || '',
    code: row.code || '',
    name: row.name || '',
    valueType,
    maxLength: row.maxLength === null || row.maxLength === undefined ? '' : String(row.maxLength),
    maxValue: row.maxValue === null || row.maxValue === undefined ? '' : String(row.maxValue),
    options: valueType === VALUE_TYPES.LIST ? options : [],
    storageEncrypted: Boolean(row.storageEncrypted),
    displayEncrypted: Boolean(row.displayEncrypted),
    maskType,
    maskPrefix:
      maskConfig && maskConfig.prefix !== null && maskConfig.prefix !== undefined
        ? String(maskConfig.prefix)
        : '',
    maskSuffix:
      maskConfig && maskConfig.suffix !== null && maskConfig.suffix !== undefined
        ? String(maskConfig.suffix)
        : '',
    defaultValue:
      row.defaultValue === null || row.defaultValue === undefined
        ? ''
        : String(row.defaultValue),
    remark: row.remark || ''
  }
  editErrors.value = emptyErrors()
  editError.value = ''
  editSaving.value = false
  editVisible.value = true
}

async function submitEdit() {
  if (editSaving.value) return
  const errors = emptyErrors()
  if (!validateDefinitionForm(editForm.value, errors, false, editCanDisplayEncrypt.value)) {
    editErrors.value = { ...errors }
    return
  }
  editErrors.value = { ...errors }
  editError.value = ''
  editSaving.value = true
  try {
    await updateDictionaryDefinition(
      editForm.value.id,
      buildPayload(editForm.value, true, editCanDisplayEncrypt.value)
    )
    ElMessage.success('修改成功')
    editVisible.value = false
    await fetchDictionaries()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      editError.value = errorMessage(requestError)
    }
  } finally {
    editSaving.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `删除字典定义「${row.name || row.code}」会同时清空所有对象上该字段已填的值，确定删除吗？`,
      '确认删除',
      {
        distinguishCancelAndClose: true,
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
  } catch {
    return
  }
  try {
    await deleteDictionaryDefinition(row.id)
    ElMessage.success('删除成功')
    await fetchDictionaries()
  } catch (requestError) {
    if (!isAuthError(requestError)) {
      ElMessage.error(errorMessage(requestError))
    }
  }
}

onMounted(fetchDictionaries)
</script>

<style scoped>
.dictionary-page {
  overflow: hidden;
}

.dictionary-tab-bar {
  padding: 4px 18px 0;
  border-bottom: 1px solid var(--admin-border);
}

.dictionary-type-tabs :deep(.el-tabs__header) {
  margin: 0;
}

.dictionary-type-tabs :deep(.el-tabs__content) {
  display: none;
}

.dictionary-type-tabs :deep(.el-tabs__nav-wrap::after) {
  display: none;
}

.dictionary-tab-panel {
  min-width: 0;
}

.dictionary-tab-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 12px 18px 10px;
}

.dictionary-tab-summary {
  color: var(--admin-text-secondary);
  font-size: 13px;
}

.dictionary-pagination {
  display: flex;
  justify-content: flex-end;
}

.dictionary-code {
  font-family: var(--admin-font-mono);
  font-size: 12px;
}

.dictionary-dialog-alert {
  margin-bottom: 16px;
}

.dictionary-field-control {
  width: 100%;
}

.option-editor {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.option-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.option-fields {
  display: flex;
  gap: 8px;
  flex: 1 1 320px;
  min-width: 0;
}

.option-fields .el-input {
  flex: 1;
}

.option-actions {
  display: flex;
  align-items: center;
  gap: 2px;
  flex: 0 0 auto;
}

.encrypt-field {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.mask-editor {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.mask-custom-row {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  width: 100%;
}

.mask-custom-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1 1 120px;
  min-width: 0;
}

.mask-custom-label {
  font-size: 12px;
  color: var(--admin-text-secondary);
}

.display-unsupported {
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: 100%;
}

.edit-hint {
  margin: 0;
}
</style>
