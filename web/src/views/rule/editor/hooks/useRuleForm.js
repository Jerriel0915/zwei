import { computed, nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getProductTsl } from '@/api/product/productTsl'
import { addRule, getRule, validateRuleExpression } from '@/api/rule/rule'
import { getProduct, listProduct } from '@/api/product/product'
import { getRuleDraft, publishRuleDraft, saveRuleDraft } from '@/api/rule/ruleDraft'
import { ACTION_TYPES, SYSTEM_PROPERTIES, buildExpression as buildExpressionUtil, getOperators as getOperatorsUtil } from '../utils/expression'
import { createEmptyRuleForm, normalizeActionsFromApi, normalizeConditionsFromRemark, toApiRulePayload } from '../utils/ruleModel'
import { buildComparableRule, stableStringify } from '../utils/draft'

function useRuleForm({ mode, ruleId }) {
  const router = useRouter()

  const activeStep = ref(0)
  const step1Form = ref(null)
  const lastSavedTime = ref('')

  const form = ref(createEmptyRuleForm())

  const activeSnapshot = ref('')
  const currentSnapshot = ref('')
  const remoteSnapshot = ref('')
  const hasRemoteDraft = ref(false)

  const rules = {
    name: [
      { required: true, message: '请输入规则名称', trigger: 'blur' },
      { min: 1, max: 50, message: '长度在 1 到 50 个字符', trigger: 'blur' }
    ],
    productId: [
      { required: true, message: '请选择关联产品', trigger: 'change' }
    ],
    priority: [
      { type: 'number', message: '优先级必须为数字', trigger: 'change' }
    ],
    description: [
      { max: 200, message: '描述长度不能超过 200 个字符', trigger: 'blur' }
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

  const computeSnapshot = () => stableStringify(buildComparableRule(form.value))

  const getLocalDraftKey = () => {
    const id = ruleId ? String(ruleId) : 'new'
    return `ruleEditor:draft:${mode}:${id}`
  }

  const persistLocalDraft = () => {
    if (!activeSnapshot.value) return
    const payload = {
      base: activeSnapshot.value,
      selectorValue: selectorValue.value,
      form: buildComparableRule(form.value)
    }
    sessionStorage.setItem(getLocalDraftKey(), JSON.stringify(payload))
  }

  const restoreLocalDraft = () => {
    if (!activeSnapshot.value) return false
    const raw = sessionStorage.getItem(getLocalDraftKey())
    if (!raw) return false
    try {
      const parsed = JSON.parse(raw)
      if (!parsed?.base || parsed.base !== activeSnapshot.value) {
        sessionStorage.removeItem(getLocalDraftKey())
        return false
      }
      selectorValue.value = parsed.selectorValue || selectorValue.value
      if (parsed.form && typeof parsed.form === 'object') {
        Object.assign(form.value, parsed.form)
      }
      return true
    } catch (e) {
      sessionStorage.removeItem(getLocalDraftKey())
      return false
    }
  }

  const clearLocalDraft = () => {
    sessionStorage.removeItem(getLocalDraftKey())
  }

  const draftState = computed(() => {
    if (!activeSnapshot.value) return 'loading'
    if (currentSnapshot.value === activeSnapshot.value) return 'clean'
    if (remoteSnapshot.value && remoteSnapshot.value === currentSnapshot.value) return 'saved'
    return 'dirty'
  })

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
    } catch (e) {
      ElMessage.error('获取物模型属性失败')
      properties.value = [...SYSTEM_PROPERTIES]
    } finally {
      loading.value.tsl = false
    }
  }

  const hydrateConditionMeta = () => {
    const propMap = new Map(properties.value.map(p => [p.identifier, p]))
    const nameMap = new Map(properties.value.map(p => [p.name, p]))
    const fixMojibake = (val) => {
      if (typeof val !== 'string' || !val) return val
      try {
        const bytes = Uint8Array.from(val, c => c.charCodeAt(0))
        return new TextDecoder('utf-8', { fatal: false }).decode(bytes)
      } catch (e) {
        return val
      }
    }
    for (const c of form.value.conditions || []) {
      if (!propMap.has(c.field)) {
        if (c.identifier && propMap.has(c.identifier)) c.field = c.identifier
        else if (c.fieldIdentifier && propMap.has(c.fieldIdentifier)) c.field = c.fieldIdentifier
        else if (c.property && propMap.has(c.property)) c.field = c.property
        else if (nameMap.has(c.field)) c.field = nameMap.get(c.field).identifier
        else {
          const fixed = fixMojibake(c.field)
          if (fixed && nameMap.has(fixed)) c.field = nameMap.get(fixed).identifier
        }
      }

      const p = propMap.get(c.field)
      if (!p) continue
      c.dataType = p.dataType
      c.specs = p.specs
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

    const shouldReloadTsl = oldProductId !== form.value.productId || properties.value.length <= SYSTEM_PROPERTIES.length
    if (shouldReloadTsl) {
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

  const nextStep = async () => {
    if (activeStep.value === 0) {
      if (!step1Form.value?.validate) return
      try {
        await step1Form.value.validate()
        activeStep.value++
      } catch (e) {
      }
      return
    }
    if (activeStep.value === 1) {
      const expr = buildExpression()
      if (!expr && form.value.conditions.length > 0) return
      activeStep.value++
    }
  }

  const prevStep = () => {
    if (activeStep.value > 0) activeStep.value--
  }

  const validateBeforePersist = async () => {
    const expr = buildExpression()
    if (!expr) return false
    try {
      const res = await validateRuleExpression({ ruleExpression: expr })
      if (res?.ok !== true) {
        ElMessage.error('表达式校验未通过')
        return false
      }
    } catch (e) {
    }
    return true
  }

  const saveDraft = async () => {
    currentSnapshot.value = computeSnapshot()
    persistLocalDraft()

    if (mode !== 'edit') {
      lastSavedTime.value = new Date().toLocaleTimeString()
      ElMessage.success('本地草稿已保存')
      return
    }
    if (!ruleId) {
      router.replace('/404')
      return
    }
    if (!form.value.productKey) {
      ElMessage.error('产品标识缺失，请重新选择产品')
      return
    }

    loading.value.save = true
    try {
      const ok = await validateBeforePersist()
      if (!ok) return

      const payload = toApiRulePayload(form.value, form.value.enabled ? 1 : 0)
      await saveRuleDraft(ruleId, payload)
      remoteSnapshot.value = currentSnapshot.value
      hasRemoteDraft.value = true
      lastSavedTime.value = new Date().toLocaleTimeString()
      ElMessage.success('草稿保存成功')
    } catch (e) {
      ElMessage.error(`保存失败：${e?.message || '未知错误'}`)
    } finally {
      loading.value.save = false
    }
  }

  const publishRule = async () => {
    currentSnapshot.value = computeSnapshot()

    if (mode !== 'edit') {
      if (!form.value.productKey) {
        ElMessage.error('产品标识缺失，请重新选择产品')
        return
      }
      const ok = await validateBeforePersist()
      if (!ok) return

      const payload = toApiRulePayload(form.value, form.value.enabled ? 1 : 0)
      loading.value.save = true
      try {
        const res = await addRule(payload)
        if (res?.data) {
          form.value.ruleId = Number(res.data)
        }
        ElMessage.success('规则发布成功')
        clearLocalDraft()
        router.push('/iot/rule/list')
      } catch (e) {
        ElMessage.error(`保存失败：${e?.message || '未知错误'}`)
      } finally {
        loading.value.save = false
      }
      return
    }

    if (!ruleId) {
      router.replace('/404')
      return
    }

    if (currentSnapshot.value === activeSnapshot.value && !hasRemoteDraft.value) {
      ElMessage.info('当前内容与生效规则一致，无需发布')
      return
    }

    if (!remoteSnapshot.value || remoteSnapshot.value !== currentSnapshot.value) {
      await saveDraft()
      if (!remoteSnapshot.value || remoteSnapshot.value !== currentSnapshot.value) return
    }

    loading.value.save = true
    try {
      await publishRuleDraft(ruleId)
      ElMessage.success('草稿发布成功')
      clearLocalDraft()
      hasRemoteDraft.value = false
      activeSnapshot.value = currentSnapshot.value
      remoteSnapshot.value = ''
      router.push('/iot/rule/list')
    } catch (e) {
      ElMessage.error(`保存失败：${e?.message || '未知错误'}`)
    } finally {
      loading.value.save = false
    }
  }

  const initCreate = async () => {
    form.value = createEmptyRuleForm()
    resetProductContext()
    activeSnapshot.value = computeSnapshot()
    currentSnapshot.value = activeSnapshot.value
    remoteSnapshot.value = ''
    hasRemoteDraft.value = false
    restoreLocalDraft()
    if (form.value.productId) {
      await loadTslProperties(form.value.productId)
      hydrateConditionMeta()
    }
    currentSnapshot.value = computeSnapshot()
  }

  const initEdit = async () => {
    if (!ruleId) {
      router.replace('/404')
      return
    }
    loading.value.tsl = true
    try {
      const res = await getRule(ruleId)
      const data = res.data

      form.value.ruleId = data.ruleId
      form.value.name = data.ruleName || ''
      form.value.productKey = data.productKey || ''
      form.value.deviceKey = data.deviceKey || ''
      form.value.enabled = data.status === '1'
      form.value.ruleExpression = data.ruleExpression || ''
      form.value.priority = data.priority
      const { conditions, description } = normalizeConditionsFromRemark(data.remark)
      form.value.conditions = conditions
      form.value.description = description || ''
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

      activeSnapshot.value = computeSnapshot()
      currentSnapshot.value = activeSnapshot.value
      remoteSnapshot.value = ''
      hasRemoteDraft.value = false

      const hasLocal = restoreLocalDraft()
      if (hasLocal) {
        currentSnapshot.value = computeSnapshot()
        if (form.value.productId) {
          await loadTslProperties(form.value.productId)
          hydrateConditionMeta()
        }
        persistLocalDraft()
        return
      }

      try {
        const dRes = await getRuleDraft(ruleId)
        const draft = dRes?.data
        if (draft) {
          form.value.name = draft.ruleName || form.value.name
          form.value.productKey = draft.productKey || form.value.productKey
          form.value.deviceKey = draft.deviceKey || form.value.deviceKey
          form.value.enabled = String(draft.status) === '1'
          form.value.ruleExpression = draft.ruleExpression || ''
          form.value.priority = draft.priority ?? form.value.priority
          const parsed = normalizeConditionsFromRemark(draft.remark)
          form.value.conditions = parsed.conditions
          form.value.description = parsed.description || ''
          form.value.actions = normalizeActionsFromApi(draft.actionList)
          hasRemoteDraft.value = true
          currentSnapshot.value = computeSnapshot()
          remoteSnapshot.value = currentSnapshot.value
          if (form.value.productId) {
            await loadTslProperties(form.value.productId)
            hydrateConditionMeta()
          }
          persistLocalDraft()
        }
      } catch (e) {
      }
    } catch (e) {
      ElMessage.error('加载规则失败')
    } finally {
      loading.value.tsl = false
    }
  }

  let snapshotTimer = null
  const scheduleSnapshot = () => {
    if (!activeSnapshot.value) return
    if (snapshotTimer) clearTimeout(snapshotTimer)
    snapshotTimer = setTimeout(() => {
      currentSnapshot.value = computeSnapshot()
      if (currentSnapshot.value === activeSnapshot.value) {
        clearLocalDraft()
      } else {
        persistLocalDraft()
      }
    }, 200)
  }

  watch(form, () => {
    scheduleSnapshot()
  }, { deep: true })

  watch(selectorValue, () => {
    scheduleSnapshot()
  })

  const dispose = () => {
    if (snapshotTimer) clearTimeout(snapshotTimer)
  }

  return {
    activeStep,
    step1Form,
    lastSavedTime,
    form,
    rules,
    selectorValue,
    properties,
    conditionErrors,
    loading,
    actionTypes,
    draftState,
    hasRemoteDraft,
    nextStep,
    prevStep,
    handleSelectorChange,
    addCondition,
    removeCondition,
    handleFieldChange,
    addAction,
    removeAction,
    getOperators,
    getEnumOptions,
    previewExpression,
    buildExpression,
    saveDraft,
    publishRule,
    initCreate,
    initEdit,
    dispose
  }
}

export { useRuleForm }
