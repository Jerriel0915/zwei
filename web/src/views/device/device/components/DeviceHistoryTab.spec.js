import { mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import DeviceHistoryTab from './DeviceHistoryTab.vue'
import { getDeviceHistory, getDeviceHistoryDefaultRange, getDeviceHistoryFields, getDeviceHistoryLatest } from '@/api/device/device'

const chartInstance = {
  setOption: vi.fn(),
  resize: vi.fn(),
  dispose: vi.fn(),
  getDataURL: vi.fn(() => 'data:image/png;base64,stub')
}

vi.mock('echarts', () => ({
  init: vi.fn(() => chartInstance)
}))

vi.mock('@/store/modules/settings', () => ({
  default: () => ({ isDark: false })
}))

vi.mock('@/api/device/device', () => ({
  getDeviceHistory: vi.fn(),
  getDeviceHistoryDefaultRange: vi.fn(),
  getDeviceHistoryFields: vi.fn(),
  getDeviceHistoryLatest: vi.fn()
}))

const stubs = {
  'el-row': { template: '<div><slot /></div>' },
  'el-col': { template: '<div><slot /></div>' },
  'el-space': { template: '<div><slot /></div>' },
  'el-date-picker': { template: '<div />' },
  'el-input': { template: '<input />' },
  'el-select': { template: '<div><slot /></div>' },
  'el-option': { template: '<div />' },
  'el-button-group': { template: '<div><slot /></div>' },
  'el-button': { template: '<button><slot /></button>' },
  'el-alert': { template: '<div><slot /></div>' },
  'el-table-v2': { template: '<div />' },
  pagination: { template: '<div />' }
}

const SERVER_END = new Date('2024-06-20T14:30:00+08:00').getTime()
const SERVER_START = SERVER_END - 24 * 60 * 60 * 1000

const flush = async () => {
  await Promise.resolve()
  await Promise.resolve()
  await Promise.resolve()
}

const waitForCall = async (mockFn, minCalls = 1) => {
  for (let i = 0; i < 40; i += 1) {
    if (mockFn.mock.calls.length >= minCalls) {
      return
    }
    await flush()
  }
}

const mountHistory = () => mount(DeviceHistoryTab, {
  props: { deviceId: 1001, visible: true },
  global: { stubs }
})

describe('DeviceHistoryTab', () => {
  beforeEach(() => {
    vi.useRealTimers()
    vi.clearAllMocks()
    sessionStorage.clear()
    vi.stubGlobal('requestAnimationFrame', (callback) => callback())
    vi.stubGlobal('ResizeObserver', class {
      observe() {}
      unobserve() {}
      disconnect() {}
    })
    getDeviceHistoryDefaultRange.mockResolvedValue({ data: { start: SERVER_START, end: SERVER_END } })
    getDeviceHistoryFields.mockResolvedValue({ data: ['temperature', 'humidity', 'temperature'] })
    getDeviceHistory.mockResolvedValue({ data: { rows: [] } })
    getDeviceHistoryLatest.mockResolvedValue({ data: {} })
    chartInstance.setOption.mockClear()
    chartInstance.resize.mockClear()
    chartInstance.dispose.mockClear()
    chartInstance.getDataURL.mockClear()
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.unstubAllGlobals()
  })

  it('首次加载默认使用服务器最近24小时区间', async () => {
    const wrapper = mountHistory()
    await waitForCall(getDeviceHistory, 1)

    expect(getDeviceHistoryDefaultRange).toHaveBeenCalledWith(1001)
    const historyQuery = getDeviceHistory.mock.calls[0][1]
    expect(historyQuery.start).toBe(SERVER_START)
    expect(historyQuery.end).toBe(SERVER_END)
    expect(historyQuery.fields).toBe('temperature')
    wrapper.unmount()
  })

  it('浏览器刷新后仍使用服务器最近24小时区间', async () => {
    const first = mountHistory()
    await waitForCall(getDeviceHistory, 1)
    first.unmount()

    const second = mountHistory()
    await waitForCall(getDeviceHistory, 2)
    const lastHistoryQuery = getDeviceHistory.mock.calls[getDeviceHistory.mock.calls.length - 1][1]
    expect(lastHistoryQuery.start).toBe(SERVER_START)
    expect(lastHistoryQuery.end).toBe(SERVER_END)
    second.unmount()
  })

  it('用户手动重置时间后恢复最近24小时区间', async () => {
    const wrapper = mountHistory()
    await waitForCall(getDeviceHistory, 1)

    getDeviceHistoryDefaultRange.mockResolvedValueOnce({ data: { start: SERVER_START, end: SERVER_END } })
    await wrapper.vm.handleRangeChange(null)
    await waitForCall(getDeviceHistory, 2)

    const lastHistoryQuery = getDeviceHistory.mock.calls[getDeviceHistory.mock.calls.length - 1][1]
    expect(lastHistoryQuery.start).toBe(SERVER_START)
    expect(lastHistoryQuery.end).toBe(SERVER_END)
    wrapper.unmount()
  })

  it('字段变化后立即按多选字段重新查询', async () => {
    const wrapper = mountHistory()
    await waitForCall(getDeviceHistory, 1)

    wrapper.vm.selectedFields = ['temperature', 'humidity']
    await wrapper.vm.handleFieldChange()
    await waitForCall(getDeviceHistoryLatest, 1)

    const latestHistoryQuery = getDeviceHistory.mock.calls[getDeviceHistory.mock.calls.length - 1][1]
    const latestRealtimeQuery = getDeviceHistoryLatest.mock.calls[getDeviceHistoryLatest.mock.calls.length - 1][1]
    expect(latestHistoryQuery.fields).toBe('temperature,humidity')
    expect(latestRealtimeQuery.fields).toBe('temperature,humidity')
    wrapper.unmount()
  })

  it('时间区间变更后使用最新时间参数请求并重绘图表', async () => {
    getDeviceHistory.mockResolvedValueOnce({
      data: {
        rows: [
          { timestamp: SERVER_START + 60_000, field: 'temperature', value: 21.5 }
        ]
      }
    })
    const wrapper = mountHistory()
    await waitForCall(getDeviceHistory, 1)

    const nextStart = SERVER_START + 2 * 60 * 60 * 1000
    const nextEnd = SERVER_END + 2 * 60 * 60 * 1000
    wrapper.vm.range = [new Date(nextStart), new Date(nextEnd)]
    await wrapper.vm.handleRangeChange([new Date(nextStart), new Date(nextEnd)])
    await waitForCall(getDeviceHistory, 2)
    await flush()

    const lastHistoryQuery = getDeviceHistory.mock.calls[getDeviceHistory.mock.calls.length - 1][1]
    expect(lastHistoryQuery.start).toBe(nextStart)
    expect(lastHistoryQuery.end).toBe(nextEnd)
    expect(chartInstance.setOption).toHaveBeenCalled()
    wrapper.unmount()
  })

  it('相同查询命中缓存避免重复请求历史接口', async () => {
    const wrapper = mountHistory()
    await waitForCall(getDeviceHistory, 1)

    const firstCallCount = getDeviceHistory.mock.calls.length
    await wrapper.vm.refreshAll({ resetRetry: true })
    await flush()

    expect(getDeviceHistory.mock.calls.length).toBe(firstCallCount)
    wrapper.unmount()
  })

  it('每1秒轮询一次最新值接口', async () => {
    vi.useFakeTimers()
    const wrapper = mountHistory()
    await waitForCall(getDeviceHistoryLatest, 1)

    const initialCalls = getDeviceHistoryLatest.mock.calls.length
    await vi.advanceTimersByTimeAsync(1000)
    await flush()
    expect(getDeviceHistoryLatest.mock.calls.length).toBe(initialCalls + 1)
    wrapper.unmount()
  })

  it.each([
    ['500', new Error('Request failed with status code 500')],
    ['429', new Error('Request failed with status code 429')],
    ['timeout', new Error('timeout of 10000ms exceeded')]
  ])('刷新在%s异常下最多自动重试3次并停止', async (_, error) => {
    vi.useFakeTimers()
    getDeviceHistoryFields.mockRejectedValue(error)

    const wrapper = mountHistory()
    await waitForCall(getDeviceHistoryFields, 1)

    await vi.advanceTimersByTimeAsync(10000)
    await flush()

    expect(getDeviceHistoryFields.mock.calls.length).toBe(4)
    expect(wrapper.vm.errorMessage).toContain('已重试3次')
    wrapper.unmount()
  })

  it('实时接口失败时仍完成历史图表重绘', async () => {
    getDeviceHistory.mockResolvedValue({
      data: {
        rows: [
          { timestamp: SERVER_START + 120_000, field: 'temperature', value: 20.3 }
        ]
      }
    })
    getDeviceHistoryLatest.mockRejectedValueOnce(new Error('latest failed'))

    const wrapper = mountHistory()
    await waitForCall(getDeviceHistory, 1)
    await flush()

    expect(chartInstance.setOption).toHaveBeenCalled()
    wrapper.unmount()
  })

  it('时间格式化输出本地可读格式', async () => {
    const wrapper = mountHistory()
    await waitForCall(getDeviceHistory, 1)

    const formatted = wrapper.vm.formatTimestamp(SERVER_END)
    expect(formatted).toMatch(/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/)
    wrapper.unmount()
  })
})
