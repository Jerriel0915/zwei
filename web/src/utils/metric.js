export function formatNumber(value, fractionDigits = 0) {
  const safe = Number(value || 0)
  return safe.toLocaleString('zh-CN', {
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits
  })
}

export function formatUnit(value, unit = '') {
  const safe = Number(value || 0)
  const abs = Math.abs(safe)
  if (abs >= 1e9) {
    return `${(safe / 1e9).toFixed(2)}G${unit}`
  }
  if (abs >= 1e6) {
    return `${(safe / 1e6).toFixed(2)}M${unit}`
  }
  if (abs >= 1e3) {
    return `${(safe / 1e3).toFixed(2)}K${unit}`
  }
  return `${formatNumber(safe)}${unit}`
}
