import { describe, expect, it } from 'vitest'
import cache from './cache'

describe('cache plugin type safety', () => {
  it('rejects schema mismatch for local json write', () => {
    expect(() => cache.local.setJSON('layout-setting', 'invalid')).toThrow()
  })

  it('removes invalid json payload on read', () => {
    localStorage.setItem('layout-setting', '{invalid-json')
    const result = cache.local.getJSON('layout-setting')
    expect(result).toBeNull()
    expect(localStorage.getItem('layout-setting')).toBeNull()
  })
})
