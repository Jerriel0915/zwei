function createEmptyRuleForm() {
  return {
    ruleId: undefined,
    name: '',
    productId: undefined,
    productKey: '',
    productName: '',
    deviceKey: '',
    enabled: true,
    priority: 0,
    description: '',
    logical: 'AND',
    conditions: [],
    actions: [],
    ruleExpression: ''
  }
}

function normalizeActionsFromApi(actionList) {
  return (actionList || []).map(a => {
    const type = a.actionType || 'log'
    let parsed = {}
    try {
      parsed = JSON.parse(a.actionParams || '{}')
    } catch (e) {
      parsed = {}
    }
    return {
      id: Date.now() + Math.random(),
      type,
      message: parsed.message || '',
      level: parsed.level || 'INFO',
      serviceName: parsed.serviceName || '',
      payload: parsed.payload || ''
    }
  })
}

function normalizeActionsToApi(actions) {
  return (actions || []).map(a => {
    const { id, type, ...rest } = a || {}
    return {
      actionType: type,
      actionParams: JSON.stringify(rest)
    }
  })
}

function normalizeConditionsFromRemark(remark) {
  try {
    const parsed = JSON.parse(remark || '[]')
    if (Array.isArray(parsed)) {
      return {
        conditions: parsed.map((c) => {
          let field = c?.field ?? c?.identifier ?? c?.fieldIdentifier ?? c?.property ?? c?.prop ?? ''
          if (field && typeof field === 'object') {
            field = field.identifier ?? field.value ?? field.key ?? ''
          }
          const id = c?.id ?? (Date.now() + Math.random())
          const op = c?.op ?? c?.operator ?? ''
          const value = c?.value ?? c?.threshold ?? c?.val
          return { ...c, id, field, op, value }
        }),
        description: ''
      }
    }
    if (parsed && typeof parsed === 'object') {
      const conditions = Array.isArray(parsed.conditions) ? parsed.conditions.map((c) => {
        let field = c?.field ?? c?.identifier ?? c?.fieldIdentifier ?? c?.property ?? c?.prop ?? ''
        if (field && typeof field === 'object') {
          field = field.identifier ?? field.value ?? field.key ?? ''
        }
        const id = c?.id ?? (Date.now() + Math.random())
        const op = c?.op ?? c?.operator ?? ''
        const value = c?.value ?? c?.threshold ?? c?.val
        return { ...c, id, field, op, value }
      }) : []
      const description = typeof parsed.description === 'string' ? parsed.description : ''
      return { conditions, description }
    }
    return { conditions: [], description: '' }
  } catch (e) {
    return { conditions: [], description: '' }
  }
}

function toApiRulePayload(form, status) {
  return {
    ruleId: form.ruleId,
    ruleName: form.name,
    productKey: form.productKey,
    deviceKey: form.deviceKey || null,
    triggerType: 'property',
    status: String(status),
    ruleExpression: form.ruleExpression || '',
    priority: form.priority ?? 0,
    actionList: normalizeActionsToApi(form.actions),
    remark: JSON.stringify({
      conditions: form.conditions || [],
      description: form.description || ''
    })
  }
}

export { createEmptyRuleForm, normalizeActionsFromApi, normalizeConditionsFromRemark, normalizeActionsToApi, toApiRulePayload }
