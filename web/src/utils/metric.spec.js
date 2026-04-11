import { describe, expect, it } from 'vitest'
import { formatNumber, formatUnit } from './metric'

describe('metric utils', () => {
  it('formats thousand separators', () => {
    expect(formatNumber(1234567)).toBe('1,234,567')
  })

  it('formats K/M/G units', () => {
    expect(formatUnit(1500)).toBe('1.50K')
    expect(formatUnit(2_500_000)).toBe('2.50M')
    expect(formatUnit(3_500_000_000)).toBe('3.50G')
  })
})
