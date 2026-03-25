<template>
  <div class="rule-editor-container">
    <el-page-header @back="goBack" content="规则编辑器" class="mb-4"/>

    <el-steps :active="activeStep" finish-status="success" align-center class="mb-8 step-indicator">
      <el-step title="基础信息" description="设置规则名称与对象"/>
      <el-step title="规则配置" description="配置触发条件与动作"/>
      <el-step title="确认发布" description="预览并发布规则"/>
    </el-steps>

    <div class="step-content">
      <!-- Step 1: Basic Info -->
      <div v-show="activeStep === 0">
        <el-card class="box-card" shadow="hover">
          <template #header>
            <div class="card-header">
              <span>基础信息</span>
            </div>
          </template>
          <el-form :model="form" ref="step1Form" :rules="rules" label-width="100px" label-position="left">
            <el-row :gutter="24">
              <el-col :span="12">
                <el-form-item label="规则名称" prop="name">
                  <el-input v-model="form.name" placeholder="请输入规则名称 (1-50字符)" maxlength="50" show-word-limit
                            clearable/>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="产品/设备" prop="productId">
                  <ProductDeviceSelector
                      v-model="selectorValue"
                      :multiple="false"
                      @change="handleSelectorChange"
                  />
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="24">
              <el-col :span="24">
                <el-alert title="注意：切换产品将重置触发条件" type="info" show-icon :closable="false"/>
              </el-col>
            </el-row>
          </el-form>
        </el-card>
      </div>

      <!-- Step 2: Configuration -->
      <div v-show="activeStep === 1">
        <!-- 触发条件 -->
        <el-card class="box-card mb-4" shadow="hover">
          <template #header>
            <div class="card-header">
              <span>触发条件</span>
              <div class="header-actions">
                <el-radio-group v-model="form.logical" size="small">
                  <el-radio-button label="AND">满足所有 (AND)</el-radio-button>
                  <el-radio-button label="OR">满足任一 (OR)</el-radio-button>
                </el-radio-group>
                <el-button type="primary" size="small" icon="Plus" @click="addCondition" class="ml-2">
                  新增条件
                </el-button>
              </div>
            </div>
          </template>

          <div v-if="form.conditions.length === 0" class="empty-state">
            <el-empty description="暂无触发条件，请点击右上角新增" :image-size="60"/>
          </div>

          <draggable
              v-model="form.conditions"
              item-key="id"
              handle=".drag-handle"
              class="list-container"
              animation="200"
          >
            <template #item="{ element, index }">
              <div class="list-item">
                <div class="drag-handle">
                  <el-icon>
                    <Rank/>
                  </el-icon>
                </div>
                <div class="item-content">
                  <el-row :gutter="12" align="middle">
                    <el-col :span="8">
                      <el-select
                          v-model="element.field"
                          placeholder="选择属性"
                          filterable
                          class="w-full"
                          @change="(val) => handleFieldChange(val, element)"
                      >
                        <el-option
                            v-for="p in properties"
                            :key="p.identifier"
                            :label="p.name"
                            :value="p.identifier"
                        >
                          <span style="float: left">{{ p.name }}</span>
                          <span style="float: right; color: var(--el-text-color-secondary); font-size: 12px">{{
                              p.identifier
                            }}</span>
                        </el-option>
                      </el-select>
                    </el-col>
                    <el-col :span="4">
                      <el-select v-model="element.op" placeholder="运算符" class="w-full">
                        <el-option
                            v-for="op in getOperators(element.dataType)"
                            :key="op.value"
                            :label="op.label"
                            :value="op.value"
                        />
                      </el-select>
                    </el-col>
                    <el-col :span="10">
                      <el-input
                          v-if="['empty','not_empty'].includes(element.op)"
                          model-value="无需输入"
                          disabled
                          class="w-full"
                      />
                      <el-input-number
                          v-else-if="['int','float','double','long'].includes(element.dataType)"
                          v-model="element.value"
                          class="w-full"
                          :min="element.specs?.min !== undefined ? Number(element.specs.min) : undefined"
                          :max="element.specs?.max !== undefined ? Number(element.specs.max) : undefined"
                          :step="element.specs?.step !== undefined ? Number(element.specs.step) : 1"
                          controls-position="right"
                      />
                      <el-date-picker
                          v-else-if="element.dataType === 'date'"
                          v-model="element.value"
                          class="w-full"
                          type="datetime"
                          value-format="YYYY-MM-DD HH:mm:ss"
                          placeholder="选择时间"
                      />
                      <el-select
                          v-else-if="['bool','enum'].includes(element.dataType)"
                          v-model="element.value"
                          class="w-full"
                          placeholder="请选择"
                          filterable
                          clearable
                      >
                        <el-option
                            v-for="opt in getEnumOptions(element)"
                            :key="String(opt.value)"
                            :label="opt.label"
                            :value="opt.value"
                        />
                      </el-select>
                      <el-input
                          v-else
                          v-model="element.value"
                          class="w-full"
                          placeholder="输入值"
                          clearable
                      />
                    </el-col>
                    <el-col :span="2" class="text-right">
                      <el-button
                          type="danger"
                          icon="Delete"
                          circle
                          plain
                          size="small"
                          @click="removeCondition(index)"
                      />
                    </el-col>
                  </el-row>
                  <div v-if="conditionErrors[index]" class="condition-error">
                    {{ conditionErrors[index] }}
                  </div>
                </div>
              </div>
            </template>
          </draggable>

          <div class="expr-preview mt-4">
            <div class="label">表达式预览：</div>
            <el-input
                :model-value="previewExpression"
                readonly
                placeholder="自动生成的 Aviator 表达式"
            >
              <template #append>
                <el-button icon="VideoPlay" @click="buildExpression">生成</el-button>
              </template>
            </el-input>
          </div>
        </el-card>

        <!-- 执行动作 -->
        <el-card class="box-card mb-4" shadow="hover">
          <template #header>
            <div class="card-header">
              <span>执行动作</span>
              <el-button type="primary" size="small" icon="Plus" @click="addAction">
                新增动作
              </el-button>
            </div>
          </template>

          <div v-if="form.actions.length === 0" class="empty-state">
            <el-empty description="暂无执行动作" :image-size="60"/>
          </div>

          <draggable
              v-model="form.actions"
              item-key="id"
              handle=".drag-handle"
              class="list-container"
              animation="200"
          >
            <template #item="{ element, index }">
              <div class="list-item">
                <div class="drag-handle">
                  <el-icon>
                    <Rank/>
                  </el-icon>
                </div>
                <div class="item-content">
                  <el-row :gutter="12" align="middle">
                    <el-col :span="5">
                      <el-select v-model="element.type" placeholder="动作类型" class="w-full">
                        <el-option v-for="a in actionTypes" :key="a.value" :label="a.label" :value="a.value"/>
                      </el-select>
                    </el-col>

                    <!-- Dynamic Action Config -->
                    <el-col :span="17">
                      <div v-if="element.type === 'service'" class="flex gap-2">
                        <el-select v-model="element.serviceName" placeholder="选择服务" class="flex-1" filterable
                                   allow-create default-first-option>
                          <el-option label="重启设备" value="reboot"/>
                          <el-option label="开启" value="turnOn"/>
                          <el-option label="关闭" value="turnOff"/>
                        </el-select>
                        <el-input v-model="element.payload" placeholder='{"param": "value"}' class="flex-1"/>
                      </div>
                      <div v-else-if="element.type === 'alert'" class="flex gap-2">
                        <el-select v-model="element.level" placeholder="级别" style="width: 120px">
                          <el-option label="INFO" value="INFO"/>
                          <el-option label="WARN" value="WARN"/>
                          <el-option label="ERROR" value="ERROR"/>
                        </el-select>
                        <el-input v-model="element.message" placeholder="告警内容" class="flex-1"/>
                      </div>
                      <div v-else class="flex gap-2">
                        <el-input v-model="element.message" placeholder="日志内容" class="flex-1"/>
                      </div>
                    </el-col>

                    <el-col :span="2" class="text-right">
                      <el-button
                          type="danger"
                          icon="Delete"
                          circle
                          plain
                          size="small"
                          @click="removeAction(index)"
                      />
                    </el-col>
                  </el-row>
                </div>
              </div>
            </template>
          </draggable>
        </el-card>
      </div>

      <!-- Step 3: Review -->
      <div v-show="activeStep === 2">
        <el-card class="box-card" shadow="hover">
          <template #header>
            <div class="card-header">
              <span>规则预览</span>
            </div>
          </template>
          <el-descriptions title="基本信息" :column="2" border>
            <el-descriptions-item label="规则名称">{{ form.name }}</el-descriptions-item>
            <el-descriptions-item label="关联产品">{{ form.productName || form.productKey }}</el-descriptions-item>
            <el-descriptions-item label="触发逻辑">{{ form.logical }}</el-descriptions-item>
            <el-descriptions-item label="状态">{{ form.enabled ? '启用' : '停用' }}</el-descriptions-item>
          </el-descriptions>

          <div class="mt-4">
            <div class="font-bold mb-2">Aviator 表达式</div>
            <el-input type="textarea" :rows="3" v-model="form.ruleExpression" readonly/>
          </div>

          <div class="mt-4">
            <div class="font-bold mb-2">执行动作 ({{ form.actions.length }})</div>
            <ul class="pl-5">
              <li v-for="(action, idx) in form.actions" :key="idx">
                {{ action.type }} - {{ action.message || action.serviceName }}
              </li>
            </ul>
          </div>
        </el-card>
      </div>
    </div>

    <!-- Footer Actions -->
    <div class="footer-bar">
      <div class="left-info">
        <span v-if="lastSavedTime" class="save-time">
          <el-icon><Clock/></el-icon> 上次保存: {{ lastSavedTime }}
        </span>
      </div>
      <div class="right-actions">
        <el-button v-if="activeStep > 0" @click="prevStep">上一步</el-button>
        <el-button v-if="activeStep < 2" type="primary" @click="nextStep">下一步</el-button>
        <el-button v-if="activeStep === 2" type="success" @click="publishRule" :loading="loading.save">发布规则
        </el-button>
        <el-button @click="saveDraft" :loading="loading.save" plain>保存草稿</el-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import draggable from 'vuedraggable'
import { Clock, Rank } from '@element-plus/icons-vue'
import { getProductTsl } from '@/api/product/productTsl'
import { addRule, getRule, updateRule, validateRuleExpression } from '@/api/rule/rule'
import { getProduct, listProduct } from '@/api/product/product'
import ProductDeviceSelector from './components/ProductDeviceSelector.vue'
import { ACTION_TYPES, SYSTEM_PROPERTIES, buildExpression as buildExpressionUtil, getOperators as getOperatorsUtil } from './utils/expression'
import { createEmptyRuleForm, normalizeActionsFromApi, normalizeConditionsFromRemark, toApiRulePayload } from './utils/ruleModel'

const route = useRoute()
const router = useRouter()

const activeStep = ref(0)
const step1Form = ref(null)
const lastSavedTime = ref('')
const autoSaveTimer = ref(null)

const form = ref(createEmptyRuleForm())

const rules = {
  name: [
    { required: true, message: '请输入规则名称', trigger: 'blur' },
    { min: 1, max: 50, message: '长度在 1 到 50 个字符', trigger: 'blur' }
  ],
  productId: [
    { required: true, message: '请选择关联产品', trigger: 'change' }
  ]
}

const selectorValue = ref('')
const properties = ref([...SYSTEM_PROPERTIES])
const conditionErrors = ref([])
const loading = ref({
  save: false,
  tsl: false
})
const actionTypes = ref(ACTION_TYPES)

const nextStep = async () => {
  if (activeStep.value === 0) {
    if (!step1Form.value?.validate) return
    try {
      await step1Form.value.validate()
      activeStep.value++
    } catch (e) {
    }
  } else if (activeStep.value === 1) {
    const expr = buildExpression()
    if (!expr && form.value.conditions.length > 0) return
    activeStep.value++
  }
}

const prevStep = () => {
  if (activeStep.value > 0) {
    activeStep.value--
  }
}

const goBack = () => {
  if (activeStep.value > 0) {
    ElMessageBox.confirm('返回列表将丢失未保存的更改，是否继续？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    }).then(() => {
      router.push('/iot/rule/list')
    })
  } else {
    router.push('/iot/rule/list')
  }
}

const handleSelectorChange = async (selected) => {
  if (!selected || selected.length === 0) {
    resetProductContext()
    return
  }

  const target = selected[0]
  const oldProductId = form.value.productId

  if (target.type === 'product') {
    form.value.productId = target.id ? Number(target.id) : undefined
    form.value.productKey = target.productKey || ''
    form.value.productName = target.name || ''
    form.value.deviceKey = ''
  } else {
    form.value.productId = target.productId ? Number(target.productId) : undefined
    form.value.productName = ''
    form.value.deviceKey = target.deviceKey || ''
    if (form.value.productId) {
      try {
        const pRes = await getProduct(form.value.productId)
        const p = pRes?.data
        form.value.productKey = p?.productKey || ''
        form.value.productName = p?.name || ''
      } catch (e) {
      }
    }
  }

  if (oldProductId !== form.value.productId) {
    if (form.value.conditions.length > 0) {
      ElMessage.info('切换产品已重置触发条件')
      form.value.conditions = []
      form.value.ruleExpression = ''
      conditionErrors.value = []
    }
    if (form.value.productId) {
      await loadTslProperties(form.value.productId)
      hydrateConditionMeta()
    }
  }

  if (step1Form.value && typeof step1Form.value.validateField === 'function') {
    nextTick(() => {
      step1Form.value.validateField('productId')
    })
  }
}

const resetProductContext = () => {
  form.value.productId = undefined
  form.value.productKey = ''
  form.value.productName = ''
  form.value.deviceKey = ''
  selectorValue.value = ''
  properties.value = [...SYSTEM_PROPERTIES]
  form.value.conditions = []
  form.value.ruleExpression = ''
  conditionErrors.value = []
}

const loadTslProperties = async (productId) => {
  loading.value.tsl = true
  try {
    const res = await getProductTsl(productId)
    let tsl = res.data?.tsl || {}
    if (typeof tsl === 'string') {
      try {
        tsl = JSON.parse(tsl)
      } catch (e) {
        tsl = {}
      }
    }
    const tslProps = (tsl.properties || []).map((p) => ({
      identifier: p.identifier,
      name: p.name,
      dataType: p.dataType?.type || 'text',
      specs: p.dataType?.specs || {},
      isSystem: false
    }))
    properties.value = [...SYSTEM_PROPERTIES, ...tslProps]
  } catch (error) {
    ElMessage.error('获取物模型属性失败')
    properties.value = [...SYSTEM_PROPERTIES]
  } finally {
    loading.value.tsl = false
  }
}

const getOperators = (dataType) => getOperatorsUtil(dataType || 'text')

const addCondition = () => {
  if (!form.value.productId) {
    ElMessage.warning('请先选择产品/设备')
    return
  }
  form.value.conditions.push({
    id: Date.now() + Math.random(),
    field: '',
    op: '',
    value: undefined,
    dataType: 'text',
    specs: {}
  })
}

const removeCondition = (index) => {
  form.value.conditions.splice(index, 1)
  conditionErrors.value.splice(index, 1)
}

const handleFieldChange = (fieldIdentifier, conditionItem) => {
  const prop = properties.value.find(p => p.identifier === fieldIdentifier)
  if (!prop) return
  conditionItem.dataType = prop.dataType
  conditionItem.specs = prop.specs
  conditionItem.value = undefined
  const validOps = getOperators(prop.dataType)
  conditionItem.op = validOps.length > 0 ? validOps[0].value : ''
}

const addAction = () => {
  form.value.actions.push({
    id: Date.now() + Math.random(),
    type: 'log',
    message: '',
    level: 'INFO',
    serviceName: '',
    payload: ''
  })
}

const removeAction = (index) => {
  form.value.actions.splice(index, 1)
}

const getEnumOptions = (element) => {
  const specs = element?.specs || {}
  const entries = Object.entries(specs)
  if (entries.length === 0 && element?.dataType === 'bool') {
    return [
      { value: 0, label: '否' },
      { value: 1, label: '是' }
    ]
  }
  return entries.map(([k, v]) => {
    const keyStr = String(k)
    const value = /^-?\d+(\.\d+)?$/.test(keyStr) ? Number(keyStr) : keyStr
    return { value, label: String(v) }
  })
}

const hydrateConditionMeta = () => {
  const propMap = new Map(properties.value.map(p => [p.identifier, p]))
  for (const c of form.value.conditions || []) {
    const p = propMap.get(c.field)
    if (!p) continue
    c.dataType = p.dataType
    c.specs = p.specs
  }
}

const previewExpression = computed(() => {
  const { expression } = buildExpressionUtil({
    conditions: form.value.conditions,
    logical: form.value.logical,
    strict: false
  })
  return expression
})

const buildExpression = () => {
  const { expression, errors } = buildExpressionUtil({
    conditions: form.value.conditions,
    logical: form.value.logical,
    strict: true
  })
  conditionErrors.value = errors
  if (!expression && form.value.conditions.length > 0) {
    ElMessage.error('请修正规则配置错误')
    return ''
  }
  form.value.ruleExpression = expression
  return expression
}

const saveDraft = async () => {
  await handleSave(2)
}

const publishRule = async () => {
  const expr = buildExpression()
  if (!expr) return
  try {
    const res = await validateRuleExpression({ ruleExpression: expr })
    if (res?.ok !== true) {
      ElMessage.error('表达式校验未通过')
      return
    }
  } catch (e) {
  }
  await handleSave(1)
}

const handleSave = async (status) => {
  if (status !== 2) {
    const expr = buildExpression()
    if (!expr) return
  } else {
    const { expression } = buildExpressionUtil({
      conditions: form.value.conditions,
      logical: form.value.logical,
      strict: false
    })
    form.value.ruleExpression = expression
  }

  if (!form.value.productKey) {
    ElMessage.error('产品标识缺失，请重新选择产品')
    return
  }

  const payload = toApiRulePayload(form.value, status)
  loading.value.save = true
  try {
    if (form.value.ruleId) {
      await updateRule(payload)
    } else {
      const res = await addRule(payload)
      if (res?.data) {
        form.value.ruleId = Number(res.data)
      }
    }

    ElMessage.success(status === 2 ? '草稿保存成功' : '规则发布成功')
    lastSavedTime.value = new Date().toLocaleTimeString()

    if (status === 1) {
      router.push('/iot/rule/list')
    }
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    loading.value.save = false
  }
}

const initData = async () => {
  const id = route?.query?.id || route?.params?.ruleId
  if (id) {
    loading.value.tsl = true
    try {
      const res = await getRule(id)
      const data = res.data
      form.value.ruleId = data.ruleId
      form.value.name = data.ruleName || ''
      form.value.productKey = data.productKey || ''
      form.value.deviceKey = data.deviceKey || ''
      form.value.enabled = data.status === '1'
      form.value.ruleExpression = data.ruleExpression || ''
      form.value.conditions = normalizeConditionsFromRemark(data.remark)
      form.value.actions = normalizeActionsFromApi(data.actionList)

      if (form.value.productKey) {
        try {
          const pRes = await listProduct({ pageNum: 1, pageSize: 1, productKey: form.value.productKey })
          const p = (pRes?.rows || [])[0]
          if (p) {
            form.value.productId = Number(p.id)
            form.value.productName = p.name || ''
            selectorValue.value = `product-${p.id}`
          }
        } catch (e) {
        }
      }
      if (form.value.productId) {
        await loadTslProperties(form.value.productId)
        hydrateConditionMeta()
      }
    } catch (e) {
      ElMessage.error('加载规则失败')
    } finally {
      loading.value.tsl = false
    }
  }
}

onMounted(() => {
  initData()
  autoSaveTimer.value = setInterval(() => {
    if (form.value.name && form.value.productId) {
      if (form.value.ruleId) {
        saveDraft()
      }
    }
  }, 30000)
})

onBeforeUnmount(() => {
  if (autoSaveTimer.value) clearInterval(autoSaveTimer.value)
})

</script>

<style scoped lang="scss">
@use "./styles/variables.scss" as *;

.rule-editor-container {
  padding: $spacing-large;
  background-color: #f5f7fa;
  min-height: 100vh;
  padding-bottom: 80px; /* Space for footer */
}

.step-indicator {
  max-width: 800px;
  margin: 0 auto 32px;
}

.step-content {
  max-width: 1000px;
  margin: 0 auto;
}

.box-card {
  border-radius: $border-radius-base;

  :deep(.el-card__header) {
    padding: $spacing-medium $spacing-large;
    border-bottom: 1px solid $border-color-base;
  }

  :deep(.el-card__body) {
    padding: $spacing-large;
  }
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: bold;
  font-size: $font-size-large;
  color: $text-color-primary;
}

.list-container {
  display: flex;
  flex-direction: column;
  gap: $spacing-medium;
}

.list-item {
  display: flex;
  align-items: center;
  background: #fff;
  border: 1px solid $border-color-base;
  border-radius: $border-radius-base;
  padding: $spacing-medium;
  transition: all 0.3s;

  &:hover {
    box-shadow: $box-shadow-base;
    border-color: $primary-color;
  }

  .drag-handle {
    cursor: move;
    padding: 0 $spacing-medium;
    color: $text-color-secondary;
    display: flex;
    align-items: center;

    &:hover {
      color: $primary-color;
    }
  }

  .item-content {
    flex: 1;
  }
}

.condition-error {
  margin-top: 8px;
  color: var(--el-color-danger);
  font-size: 12px;
}

.empty-state {
  padding: 40px 0;
  text-align: center;
}

.footer-bar {
  position: fixed;
  bottom: 0;
  left: 0; // Adjust if sidebar exists, but fixed is relative to viewport
  right: 0;
  background: #fff;
  padding: 16px 24px;
  box-shadow: 0 -2px 10px rgba(0, 0, 0, 0.05);
  display: flex;
  justify-content: space-between;
  align-items: center;
  z-index: 999;
  /* Adjust for sidebar width if necessary, or just use 100% width */
}

.w-full {
  width: 100%;
}

.flex {
  display: flex;
}

.gap-2 {
  gap: 8px;
}

.flex-1 {
  flex: 1;
}

.ml-2 {
  margin-left: 8px;
}

.mb-4 {
  margin-bottom: 16px;
}

.mb-8 {
  margin-bottom: 32px;
}

.mt-4 {
  margin-top: 16px;
}

.pl-5 {
  padding-left: 20px;
}

.font-bold {
  font-weight: bold;
}

.text-right {
  text-align: right;
}

.text-gray-500 {
  color: #909399;
}

.text-sm {
  font-size: 12px;
}

.ml-4 {
  margin-left: 16px;
}

.save-time {
  display: flex;
  align-items: center;
  gap: 4px;
  color: #909399;
  font-size: 12px;
}
</style>
