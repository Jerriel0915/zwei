function stableStringify(value) {
  const seen = new WeakSet()
  const helper = (v) => {
    if (v === null) return null
    const t = typeof v
    if (t === 'string' || t === 'number' || t === 'boolean') return v
    if (t === 'undefined') return null
    if (t !== 'object') return String(v)
    if (v instanceof Date) return v.toISOString()
    if (Array.isArray(v)) return v.map(helper)
    if (seen.has(v)) return null
    seen.add(v)
    const keys = Object.keys(v).sort()
    const obj = {}
    for (const k of keys) {
      obj[k] = helper(v[k])
    }
    return obj
  }
  return JSON.stringify(helper(value))
}

function buildComparableRule(form) {
  return {
    ruleId: form.ruleId ?? null,
    name: form.name ?? '',
    productId: form.productId ?? null,
    productKey: form.productKey ?? '',
    deviceKey: form.deviceKey ?? '',
    enabled: !!form.enabled,
    priority: form.priority ?? 0,
    description: form.description ?? '',
    logical: form.logical ?? 'AND',
    conditions: form.conditions || [],
    actions: form.actions || [],
    ruleExpression: form.ruleExpression ?? ''
  }
}

export { buildComparableRule, stableStringify }

