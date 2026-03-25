const SYSTEM_PROPERTIES = [
  { identifier: 'reportTime', name: '系统级：上报时间', dataType: 'date', isSystem: true },
  { identifier: 'createTime', name: '系统级：创建时间', dataType: 'date', isSystem: true },
  { identifier: 'updateTime', name: '系统级：更新时间', dataType: 'date', isSystem: true },
  { identifier: 'deviceId', name: '系统级：设备ID', dataType: 'text', isSystem: true },
  { identifier: 'deviceName', name: '系统级：设备名称', dataType: 'text', isSystem: true }
]

const ALL_OPERATORS = [
  { label: '等于 (==)', value: '==', types: ['int', 'float', 'double', 'long', 'text', 'string', 'date', 'bool', 'enum'] },
  { label: '不等于 (!=)', value: '!=', types: ['int', 'float', 'double', 'long', 'text', 'string', 'date', 'bool', 'enum'] },
  { label: '大于 (>)', value: '>', types: ['int', 'float', 'double', 'long', 'date'] },
  { label: '小于 (<)', value: '<', types: ['int', 'float', 'double', 'long', 'date'] },
  { label: '大于等于 (>=)', value: '>=', types: ['int', 'float', 'double', 'long', 'date'] },
  { label: '小于等于 (<=)', value: '<=', types: ['int', 'float', 'double', 'long', 'date'] },
  { label: '包含 (contains)', value: 'contains', types: ['text', 'string'] },
  { label: '属于 (in)', value: 'in', types: ['int', 'float', 'double', 'long', 'text', 'string', 'enum', 'bool', 'date'] },
  { label: '不属于 (not in)', value: 'not in', types: ['int', 'float', 'double', 'long', 'text', 'string', 'enum', 'bool', 'date'] },
  { label: '正则匹配 (regex)', value: 'regex', types: ['text', 'string'] },
  { label: '为空 (empty)', value: 'empty', types: ['int', 'float', 'double', 'long', 'text', 'string', 'date', 'bool', 'enum'] },
  { label: '不为空 (not empty)', value: 'not_empty', types: ['int', 'float', 'double', 'long', 'text', 'string', 'date', 'bool', 'enum'] }
]

const ACTION_TYPES = [
  { label: '发送告警', value: 'alert' },
  { label: '服务调用', value: 'service' },
  { label: '记录日志', value: 'log' }
]

function getOperators(dataType) {
  return ALL_OPERATORS.filter(op => op.types.includes(dataType))
}

function escapeAviatorString(val) {
  return String(val)
    .replace(/\\/g, '\\\\')
    .replace(/\r/g, '\\r')
    .replace(/\n/g, '\\n')
    .replace(/\t/g, '\\t')
    .replace(/'/g, "\\'")
}

function toAviatorLiteral(value, dataType) {
  if (['text', 'string', 'date'].includes(dataType)) return `'${escapeAviatorString(value)}'`
  if (['enum', 'bool'].includes(dataType)) {
    const str = String(value)
    if (/^-?\d+(\.\d+)?$/.test(str)) return str
    return `'${escapeAviatorString(str)}'`
  }
  return String(value)
}

function parseListValue(value) {
  const list = String(value)
    .split(/[,，]/)
    .map(s => s.trim())
    .filter(Boolean)
  return Array.from(new Set(list))
}

function validateCondition(condition) {
  if (!condition?.field) return '请选择属性'
  if (!condition?.op) return '请选择运算符'
  if (['empty', 'not_empty'].includes(condition.op)) return null
  if (condition.value === undefined || condition.value === null || condition.value === '') return '请输入目标值'
  if (['in', 'not in'].includes(condition.op)) {
    const list = parseListValue(condition.value)
    if (list.length === 0) return '请输入集合值'
  }
  return null
}

function buildExpression({ conditions, logical, strict }) {
  const errors = []
  const parts = []

  for (let i = 0; i < (conditions || []).length; i++) {
    const c = conditions[i]
    const error = validateCondition(c)
    if (error) {
      errors[i] = error
      continue
    }

    errors[i] = null

    const field = c.field
    const op = c.op
    const dataType = c.dataType || 'text'

    if (op === 'empty') {
      parts.push(`string.length(str(${field})) == 0`)
      continue
    }
    if (op === 'not_empty') {
      parts.push(`string.length(str(${field})) > 0`)
      continue
    }

    if (op === 'contains') {
      parts.push(`string.contains(str(${field}), ${toAviatorLiteral(c.value, 'text')})`)
      continue
    }
    if (op === 'regex') {
      parts.push(`str(${field}) =~ ${toAviatorLiteral(c.value, 'text')}`)
      continue
    }

    if (op === 'in' || op === 'not in') {
      const list = parseListValue(c.value)
      const seqVal = list.map(v => toAviatorLiteral(v, dataType)).join(',')
      const func = `include(seq.set(${seqVal}), ${field})`
      parts.push(op === 'not in' ? `!${func}` : func)
      continue
    }

    parts.push(`${field} ${op} ${toAviatorLiteral(c.value, dataType)}`)
  }

  const hasError = errors.some(e => !!e)
  const joiner = logical === 'OR' ? ' || ' : ' && '
  const expression = strict && hasError ? '' : (parts.length > 0 ? parts.join(joiner) : '')
  const ok = !hasError && expression.length > 0
  return { expression, errors, ok }
}

export { ACTION_TYPES, ALL_OPERATORS, SYSTEM_PROPERTIES, buildExpression, getOperators, parseListValue, validateCondition }
