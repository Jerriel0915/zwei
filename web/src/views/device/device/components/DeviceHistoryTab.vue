<template>
  <div class="history-tab">
    <el-row :gutter="12" class="toolbar">
      <el-col :span="24">
        <el-space wrap fill>
          <el-date-picker
            v-model="range"
            type="datetimerange"
            format="YYYY-MM-DD HH:mm:ss"
            :shortcuts="shortcuts"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            @change="handleRangeChange"
          />
          <el-select
            v-model="selectedFields"
            class="fields-select"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            placeholder="请选择字段"
            :loading="fieldLoading"
            @change="handleFieldChange"
          >
            <el-option v-for="field in fieldOptions" :key="field" :label="field" :value="field" />
          </el-select>
          <el-button-group>
            <el-button v-for="item in quickGranularity" :key="item.value" @click="setQuickRange(item.value)">
              {{ item.label }}
            </el-button>
          </el-button-group>
          <el-button type="primary" icon="Refresh" :loading="loading" @click="refreshAll">刷新</el-button>
          <el-button icon="Download" @click="exportCsv">导出 CSV</el-button>
          <el-button icon="Picture" @click="exportPng">导出 PNG</el-button>
        </el-space>
      </el-col>
    </el-row>

    <el-alert
      v-if="errorMessage"
      type="error"
      :title="errorMessage"
      show-icon
      class="network-alert"
      :closable="false"
    >
      <template #default>
        <el-button link type="danger" @click="retryNow">立即重试</el-button>
      </template>
    </el-alert>

    <div class="latest-panel" v-loading="realtimeLoading">
      <div v-if="selectedFields.length === 0" class="latest-empty">请选择字段后查看实时值</div>
      <div v-else-if="latestFieldCards.length === 0" class="latest-empty">暂无实时数据</div>
      <div v-else class="latest-grid">
        <div v-for="item in latestFieldCards" :key="item.field" class="latest-item">
          <span class="field-name">{{ item.field }}</span>
          <span class="field-value">{{ item.value }}</span>
          <span class="field-time">{{ item.time }}</span>
        </div>
      </div>
    </div>

    <div ref="chartRef" class="chart" v-loading="loading"></div>

    <div class="range-indicator">
      <span class="range-label">当前窗口：</span>
      <span class="range-time">{{ formatTimestamp(zoomPreviewStart || currentRange.start) }}</span>
      <span class="range-sep">至</span>
      <span class="range-time">{{ formatTimestamp(zoomPreviewEnd || currentRange.end) }}</span>
    </div>

    <div class="history-table-panel">
      <div class="history-table-toolbar">
        <el-input
          v-model="tableKeyword"
          clearable
          class="table-keyword"
          placeholder="筛选字段/值/时间"
        />
        <el-select v-model="tableSort" class="table-sorter">
          <el-option label="时间倒序" value="time_desc" />
          <el-option label="时间正序" value="time_asc" />
          <el-option label="数值倒序" value="value_desc" />
          <el-option label="数值正序" value="value_asc" />
        </el-select>
      </div>
      <div ref="tableRef" class="history-table-virtual" v-loading="loading">
        <el-table-v2
          :columns="tableColumns"
          :data="pagedRows"
          :width="tableWidth"
          :height="tableHeight"
          :row-height="40"
          fixed
        />
        <div v-if="!loading && pagedRows.length === 0" class="history-table-empty">当前条件下暂无历史记录</div>
      </div>
      <pagination
        v-show="tableTotal > 0"
        :total="tableTotal"
        v-model:page="tablePageNum"
        v-model:limit="tablePageSize"
        @pagination="handleTablePageChange"
      />
    </div>
  </div>
</template>

<script setup>
import { computed, h, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { getDeviceHistory, getDeviceHistoryDefaultRange, getDeviceHistoryFields, getDeviceHistoryLatest } from '@/api/device/device'
import cache from '@/plugins/cache'
import useSettingsStore from '@/store/modules/settings'

const props = defineProps({
  deviceId: {
    type: Number,
    required: true
  },
  visible: {
    type: Boolean,
    default: true
  }
})

const settingsStore = useSettingsStore()
const chartRef = ref(null)
const tableRef = ref(null)
const chart = ref(null)
const rows = ref([])
const loading = ref(false)
const realtimeLoading = ref(false)
const fieldLoading = ref(false)
const range = ref([])
const fieldOptions = ref([])
const selectedFields = ref([])
const latestValues = ref({})
const errorMessage = ref('')
const tableKeyword = ref('')
const tableSort = ref('time_desc')
const tablePageNum = ref(1)
const tablePageSize = ref(100)
const tableWidth = ref(960)
const tableHeight = 360
let resizeObserver = null
let initialized = false
let realtimeTimer = null
let retryTimer = null
let zoomDebounceTimer = null
let refreshRetryTimes = 0
const MAX_REFRESH_RETRY = 3
const ONE_DAY_MILLIS = 24 * 60 * 60 * 1000
const HISTORY_CACHE_KEY = 'device-history-query-cache'
const HISTORY_CACHE_TTL = 60 * 1000
const HISTORY_CACHE_MAX_ENTRIES = 30
const zoomPreviewStart = ref(null)
const zoomPreviewEnd = ref(null)
const activeZoomStart = ref(null)
const activeZoomEnd = ref(null)

const quickGranularity = [
  { label: '1小时', value: 60 * 60 * 1000 },
  { label: '6小时', value: 6 * 60 * 60 * 1000 },
  { label: '1天', value: 24 * 60 * 60 * 1000 },
  { label: '7天', value: 7 * 24 * 60 * 60 * 1000 },
  { label: '30天', value: 30 * 24 * 60 * 60 * 1000 }
]

const shortcuts = quickGranularity.map((item) => ({
  text: item.label,
  value: () => {
    const end = nowSecondTimestamp()
    return [new Date(end - item.value), new Date(end)]
  }
}))

const groupedSeries = computed(() => {
  const map = {}
  rows.value.forEach((item) => {
    const numericValue = Number(item.value)
    if (Number.isNaN(numericValue)) {
      return
    }
    if (!map[item.field]) {
      map[item.field] = []
    }
    map[item.field].push([item.timestamp, numericValue])
  })
  return Object.keys(map).map((name) => ({
    name,
    type: 'line',
    smooth: 0.2,
    showSymbol: true,
    symbol: 'circle',
    symbolSize: 6,
    lineStyle: {
      width: 2
    },
    label: {
      show: false
    },
    emphasis: {
      focus: 'series',
      label: {
        show: true,
        formatter: '{c}',
        fontSize: 12
      }
    },
    data: map[name].sort((a, b) => a[0] - b[0])
  }))
})

const tableFilteredRows = computed(() => {
  const keyword = tableKeyword.value.trim().toLowerCase()
  const byKeyword = (list) => {
    if (!keyword) return list
    return list.filter((item) => {
      const timeText = formatTimestamp(item.timestamp).toLowerCase()
      const fieldText = String(item.field || '').toLowerCase()
      const valueText = String(item.value ?? '').toLowerCase()
      return timeText.includes(keyword) || fieldText.includes(keyword) || valueText.includes(keyword)
    })
  }
  const byZoom = (list) => {
    if (activeZoomStart.value == null || activeZoomEnd.value == null) return list
    return list.filter((it) => it.timestamp >= activeZoomStart.value && it.timestamp <= activeZoomEnd.value)
  }
  const base = rows.value
  const zoomed = byZoom(base)
  return byKeyword(zoomed)
})

const currentRange = computed(() => {
  const { start, end } = getQueryRange()
  return { start, end }
})

function normalizeZoomFromOption(opt) {
  const dz = Array.isArray(opt?.dataZoom) ? opt.dataZoom : []
  // prefer value based
  const val = dz.find((z) => z.startValue != null || z.endValue != null)
  if (val) {
    return {
      start: val.startValue ?? currentRange.value.start,
      end: val.endValue ?? currentRange.value.end
    }
  }
  // fallback to percent based
  const pct = dz.find((z) => z.start != null || z.end != null)
  if (pct) {
    const total = currentRange.value.end - currentRange.value.start
    const s = currentRange.value.start + Math.max(0, (pct.start ?? 0)) / 100 * total
    const e = currentRange.value.start + Math.min(100, (pct.end ?? 100)) / 100 * total
    return { start: Math.floor(s), end: Math.floor(e) }
  }
  return { start: currentRange.value.start, end: currentRange.value.end }
}

function onDataZoom() {
  if (!chart.value) return
  const opt = chart.value.getOption()
  const { start, end } = normalizeZoomFromOption(opt)
  zoomPreviewStart.value = start
  zoomPreviewEnd.value = end
  // debounce commit to active range to avoid频繁重计算
  if (zoomDebounceTimer) {
    window.clearTimeout(zoomDebounceTimer)
  }
  zoomDebounceTimer = window.setTimeout(() => {
    activeZoomStart.value = start
    activeZoomEnd.value = end
    zoomDebounceTimer = null
  }, 150)
}

const tableSortedRows = computed(() => {
  const list = [...tableFilteredRows.value]
  if (tableSort.value === 'time_asc') {
    return list.sort((a, b) => a.timestamp - b.timestamp)
  }
  if (tableSort.value === 'time_desc') {
    return list.sort((a, b) => b.timestamp - a.timestamp)
  }
  if (tableSort.value === 'value_asc') {
    return list.sort((a, b) => Number(a.value) - Number(b.value))
  }
  if (tableSort.value === 'value_desc') {
    return list.sort((a, b) => Number(b.value) - Number(a.value))
  }
  return list
})

const tableTotal = computed(() => tableSortedRows.value.length)

const pagedRows = computed(() => {
  const start = (tablePageNum.value - 1) * tablePageSize.value
  return tableSortedRows.value.slice(start, start + tablePageSize.value)
})

const tableColumns = computed(() => [
  {
    key: 'timestamp',
    dataKey: 'timestamp',
    title: '时间',
    width: 220,
    cellRenderer: ({ rowData }) => {
      const text = formatTimestamp(rowData.timestamp)
      return h('span', { class: 'table-time-cell', title: `${text} (${rowData.timestamp})` }, text)
    }
  },
  {
    key: 'field',
    dataKey: 'field',
    title: '字段',
    width: 180,
    cellRenderer: ({ rowData }) => h('span', { title: rowData.field }, rowData.field)
  },
  {
    key: 'value',
    dataKey: 'value',
    title: '值',
    width: Math.max(tableWidth.value - 420, 220),
    cellRenderer: ({ rowData }) => h('span', { title: String(rowData.value ?? '--') }, String(rowData.value ?? '--'))
  }
])

const latestFieldCards = computed(() => selectedFields.value
  .map((field) => {
    const value = latestValues.value[field]
    if (!value) {
      return {
        field,
        value: '--',
        time: '--'
      }
    }
    return {
      field,
      value: String(value.value),
      time: formatTimestamp(value.timestamp)
    }
  }))

function nowSecondTimestamp() {
  const now = new Date()
  now.setMilliseconds(0)
  return now.getTime()
}

function normalizeTimestamp(value, fallback) {
  if (value instanceof Date) {
    const timestamp = value.getTime()
    return Number.isFinite(timestamp) && timestamp > 0 ? timestamp : fallback
  }
  const numericValue = Number(value)
  if (!Number.isFinite(numericValue) || numericValue <= 0) {
    return fallback
  }
  return numericValue
}

function setRangeWithEnd(end) {
  const normalizedEnd = normalizeTimestamp(end, nowSecondTimestamp())
  const alignedEnd = normalizedEnd - (normalizedEnd % 1000)
  range.value = [new Date(alignedEnd - ONE_DAY_MILLIS), new Date(alignedEnd)]
}

async function setDefaultRangeFromServer() {
  try {
    const response = await getDeviceHistoryDefaultRange(props.deviceId)
    const start = response?.data?.start
    const end = response?.data?.end
    if (start && end) {
      const normalizedEnd = normalizeTimestamp(end, nowSecondTimestamp())
      range.value = [new Date(normalizeTimestamp(start, normalizedEnd - ONE_DAY_MILLIS)), new Date(normalizedEnd)]
      return
    }
    setRangeWithEnd(nowSecondTimestamp())
  } catch (error) {
    setRangeWithEnd(nowSecondTimestamp())
  }
}

function getQueryRange() {
  const fallbackEnd = nowSecondTimestamp()
  const end = normalizeTimestamp(range.value?.[1], fallbackEnd)
  const start = normalizeTimestamp(range.value?.[0], end - ONE_DAY_MILLIS)
  if (start > end) {
    return {
      start: end - ONE_DAY_MILLIS,
      end
    }
  }
  return {
    start,
    end
  }
}

function formatTimestamp(timestamp) {
  if (!timestamp) {
    return '--'
  }
  const date = new Date(Number(timestamp))
  const yy = date.getFullYear()
  const mm = String(date.getMonth() + 1).padStart(2, '0')
  const dd = String(date.getDate()).padStart(2, '0')
  const hh = String(date.getHours()).padStart(2, '0')
  const mi = String(date.getMinutes()).padStart(2, '0')
  const ss = String(date.getSeconds()).padStart(2, '0')
  return `${yy}-${mm}-${dd} ${hh}:${mi}:${ss}`
}

function setQuickRange(duration) {
  const end = nowSecondTimestamp()
  range.value = [new Date(end - duration), new Date(end)]
  refreshAll({ resetRetry: true })
}

function buildHistoryQueryKey(start, end, fieldsText) {
  return `${props.deviceId}:${start}:${end}:${fieldsText}`
}

function readHistoryCache(queryKey) {
  const cacheBucket = cache.session.getJSON(HISTORY_CACHE_KEY)
  if (!cacheBucket || typeof cacheBucket !== 'object') {
    return null
  }
  const cacheItem = cacheBucket[queryKey]
  if (!cacheItem || Date.now() - cacheItem.timestamp > HISTORY_CACHE_TTL) {
    return null
  }
  return Array.isArray(cacheItem.rows) ? cacheItem.rows : null
}

function writeHistoryCache(queryKey, rowList) {
  const cacheBucket = cache.session.getJSON(HISTORY_CACHE_KEY) || {}
  cacheBucket[queryKey] = {
    timestamp: Date.now(),
    rows: rowList
  }
  const entries = Object.entries(cacheBucket).sort((a, b) => b[1].timestamp - a[1].timestamp)
  const normalized = {}
  entries.slice(0, HISTORY_CACHE_MAX_ENTRIES).forEach(([key, value]) => {
    normalized[key] = value
  })
  cache.session.setJSON(HISTORY_CACHE_KEY, normalized)
}

async function loadFieldOptions() {
  const { start, end } = getQueryRange()
  fieldLoading.value = true
  try {
    const response = await getDeviceHistoryFields(props.deviceId, { start, end })
    const list = Array.isArray(response?.data) ? response.data : []
    fieldOptions.value = [...new Set(list)]
    if (selectedFields.value.length === 0 && fieldOptions.value.length > 0) {
      selectedFields.value = [fieldOptions.value[0]]
    } else {
      selectedFields.value = selectedFields.value.filter((field) => fieldOptions.value.includes(field))
      if (selectedFields.value.length === 0 && fieldOptions.value.length > 0) {
        selectedFields.value = [fieldOptions.value[0]]
      }
    }
  } finally {
    fieldLoading.value = false
  }
}

async function loadHistory() {
  if (selectedFields.value.length === 0) {
    rows.value = []
    return
  }
  const { start, end } = getQueryRange()
  const fieldsText = selectedFields.value.join(',')
  const queryKey = buildHistoryQueryKey(start, end, fieldsText)
  loading.value = true
  try {
    const cachedRows = readHistoryCache(queryKey)
    if (cachedRows !== null) {
      rows.value = normalizeHistoryRows(cachedRows)
      return
    }
    const response = await getDeviceHistory(props.deviceId, {
      start,
      end,
      fields: fieldsText,
      pageNum: 1,
      pageSize: 1000
    })
    const normalizedRows = normalizeHistoryRows(response?.data?.rows)
    rows.value = normalizedRows
    writeHistoryCache(queryKey, normalizedRows)
  } finally {
    loading.value = false
  }
}

async function loadLatest() {
  if (selectedFields.value.length === 0) {
    latestValues.value = {}
    return
  }
  const { start, end } = getQueryRange()
  const response = await getDeviceHistoryLatest(props.deviceId, {
    start,
    end,
    fields: selectedFields.value.join(',')
  })
  latestValues.value = response?.data || {}
}

function getRefreshStageText(stage) {
  if (stage === 'fields') {
    return '字段列表接口'
  }
  if (stage === 'history') {
    return '历史数据接口'
  }
  if (stage === 'latest') {
    return '最新值接口'
  }
  return '未知接口'
}

function getErrorText(error) {
  if (!error) {
    return '未知异常'
  }
  if (typeof error === 'string') {
    return error
  }
  if (error.message) {
    return error.message
  }
  return '未知异常'
}

function buildRefreshError(stage, error) {
  const wrappedError = new Error(getErrorText(error))
  wrappedError.stage = stage
  wrappedError.raw = error
  return wrappedError
}

function normalizeHistoryRows(rowList) {
  if (!Array.isArray(rowList)) {
    return []
  }
  return rowList
    .filter((item) => item && typeof item === 'object')
    .map((item) => ({
      timestamp: normalizeTimestamp(item.timestamp, 0),
      field: typeof item.field === 'string' ? item.field : '',
      value: item.value
    }))
    .filter((item) => item.timestamp > 0 && item.field)
}

async function renderChartSafe() {
  try {
    await renderChart()
  } catch (error) {}
}

function scheduleRefreshRetry(error) {
  const stageText = getRefreshStageText(error?.stage)
  const errorText = getErrorText(error?.raw || error)
  if (refreshRetryTimes >= MAX_REFRESH_RETRY) {
    clearRetryTimer()
    errorMessage.value = `刷新失败（${stageText}：${errorText}），已重试${MAX_REFRESH_RETRY}次，请稍后手动重试`
    return
  }
  refreshRetryTimes += 1
  errorMessage.value = `刷新失败（${stageText}：${errorText}），正在进行第${refreshRetryTimes}次重试...`
  const delay = Math.min(1000 * Math.pow(2, refreshRetryTimes - 1), 4000)
  clearRetryTimer()
  retryTimer = window.setTimeout(() => {
    refreshAll({ resetRetry: false })
  }, delay)
}

async function refreshAll(options = { resetRetry: true }) {
  if (!props.visible) {
    return
  }
  if (options.resetRetry) {
    refreshRetryTimes = 0
    errorMessage.value = ''
    tablePageNum.value = 1
    clearRetryTimer()
  }
  try {
    await loadFieldOptions().catch((error) => {
      throw buildRefreshError('fields', error)
    })
    await loadHistory().catch((error) => {
      throw buildRefreshError('history', error)
    })
    await renderChartSafe()
    await loadLatestSafe().catch((error) => {
      throw buildRefreshError('latest', error)
    })
    errorMessage.value = ''
    refreshRetryTimes = 0
    clearRetryTimer()
  } catch (e) {
    scheduleRefreshRetry(e)
  }
}

async function loadLatestSafe() {
  realtimeLoading.value = true
  try {
    await loadLatest()
  } finally {
    realtimeLoading.value = false
  }
}

function retryNow() {
  refreshAll({ resetRetry: true })
}

function startRealtimeTask() {
  stopRealtimeTask()
  realtimeTimer = window.setInterval(async () => {
    if (!props.visible) {
      return
    }
    try {
      await loadLatestSafe()
      if (errorMessage.value === '实时更新失败，系统将在下一轮自动重试') {
        errorMessage.value = ''
      }
    } catch (e) {
      errorMessage.value = '实时更新失败，系统将在下一轮自动重试'
    }
  }, 1000)
}

function stopRealtimeTask() {
  if (realtimeTimer) {
    window.clearInterval(realtimeTimer)
    realtimeTimer = null
  }
}

function clearRetryTimer() {
  if (retryTimer) {
    window.clearTimeout(retryTimer)
    retryTimer = null
  }
}

function ensureChart() {
  if (!chartRef.value) {
    return
  }
  if (!chart.value) {
    chart.value = echarts.init(chartRef.value, settingsStore.isDark ? 'dark' : undefined, { renderer: 'canvas' })
    if (typeof chart.value?.on === 'function') {
      chart.value.on('datazoom', onDataZoom)
    }
  }
}

function createChartOption() {
  const hasData = groupedSeries.value.length > 0
  const { start, end } = getQueryRange()
  return {
    animationDurationUpdate: 220,
    color: settingsStore.isDark
      ? ['#5B8FF9', '#5AD8A6', '#F6BD16', '#E8684A', '#9270CA']
      : ['#3B82F6', '#10B981', '#F59E0B', '#EF4444', '#8B5CF6'],
    tooltip: {
      trigger: 'axis',
      axisPointer: {
        type: 'cross'
      },
      formatter: (params) => {
        const points = Array.isArray(params) ? params : [params]
        const timeValue = points?.[0]?.value?.[0]
        const lines = [`${formatTimestamp(timeValue)} (${timeValue || '--'})`]
        points.forEach((point) => {
          lines.push(`${point.marker}${point.seriesName}：${point.value?.[1] ?? '--'}`)
        })
        return lines.join('<br/>')
      }
    },
    legend: {
      top: 10,
      left: 16,
      textStyle: {
        fontSize: 12
      }
    },
    grid: {
      left: 56,
      right: 24,
      top: 56,
      bottom: 72
    },
    xAxis: {
      type: 'time',
      min: start,
      max: end,
      axisLabel: {
        hideOverlap: true,
        fontSize: 12
      }
    },
    yAxis: {
      type: 'value',
      scale: true,
      axisLabel: {
        fontSize: 12
      },
      splitLine: {
        lineStyle: {
          type: 'dashed'
        }
      }
    },
    dataZoom: [
      {
        type: 'inside',
        startValue: start,
        endValue: end,
        zoomLock: false
      },
      {
        type: 'slider',
        bottom: 20,
        height: 20,
        startValue: start,
        endValue: end
      }
    ],
    series: groupedSeries.value,
    graphic: hasData
      ? []
      : [{
          type: 'text',
          left: 'center',
          top: 'middle',
          style: {
            text: selectedFields.value.length === 0 ? '请选择字段后查询' : '当前时间范围暂无数据',
            fill: settingsStore.isDark ? '#94A3B8' : '#9CA3AF',
            fontSize: 14
          }
        }]
  }
}

async function renderChart() {
  await nextTick()
  ensureChart()
  if (!chart.value) {
    return
  }
  if (typeof chart.value.clear === 'function') {
    chart.value.clear()
  }
  chart.value.resize()
  chart.value.setOption(createChartOption(), true)
  try {
    // 固定总轴范围为用户选择的时间区间，避免 dataZoom 拖动后“总区间漂移”
    const start = currentRange.value.start
    const end = currentRange.value.end
    chart.value.setOption({ xAxis: { min: start, max: end } }, false)
  } catch (e) {}
}

function exportCsv() {
  const header = 'timestamp,field,value'
  const content = rows.value.map((item) => `${item.timestamp},${item.field},${item.value}`).join('\n')
  const blob = new Blob([`${header}\n${content}`], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `device_${props.deviceId}_history.csv`
  link.click()
  URL.revokeObjectURL(url)
}

function exportPng() {
  if (!chart.value) {
    return
  }
  const url = chart.value.getDataURL({
    type: 'png',
    pixelRatio: 2,
    backgroundColor: '#fff'
  })
  const link = document.createElement('a')
  link.href = url
  link.download = `device_${props.deviceId}_history.png`
  link.click()
}

async function handleRangeChange(value) {
  if (!value || !value[0] || !value[1]) {
    await setDefaultRangeFromServer()
  }
  zoomPreviewStart.value = null
  zoomPreviewEnd.value = null
  activeZoomStart.value = null
  activeZoomEnd.value = null
  refreshAll({ resetRetry: true })
}

function handleFieldChange() {
  refreshAll({ resetRetry: true })
}

function handleTablePageChange() {
  if (tablePageNum.value < 1) {
    tablePageNum.value = 1
  }
}

function handleResize() {
  if (chart.value) {
    chart.value.resize()
  }
  if (tableRef.value) {
    tableWidth.value = Math.max(tableRef.value.clientWidth - 2, 320)
  }
}

watch(() => settingsStore.isDark, async () => {
  if (chart.value) {
    if (typeof chart.value?.off === 'function') {
      chart.value.off('datazoom', onDataZoom)
    }
    chart.value.dispose()
    chart.value = null
  }
  await nextTick()
  await renderChart()
})

watch([tableKeyword, tableSort], () => {
  tablePageNum.value = 1
})

watch(tablePageSize, () => {
  tablePageNum.value = 1
})

watch(tableTotal, (value) => {
  const pageCount = Math.max(Math.ceil(value / tablePageSize.value), 1)
  if (tablePageNum.value > pageCount) {
    tablePageNum.value = pageCount
  }
})

watch(() => props.visible, async (value) => {
  if (!value) {
    stopRealtimeTask()
    return
  }
  await nextTick()
  await renderChart()
  if (!initialized) {
    initialized = true
    await refreshAll()
  }
  startRealtimeTask()
})

onMounted(async () => {
  await setDefaultRangeFromServer()
  window.addEventListener('resize', handleResize)
  if (window.ResizeObserver) {
    resizeObserver = new ResizeObserver(() => {
      handleResize()
    })
    if (chartRef.value) {
      resizeObserver.observe(chartRef.value)
    }
    if (tableRef.value) {
      resizeObserver.observe(tableRef.value)
    }
  }
  await nextTick()
  await renderChart()
  requestAnimationFrame(() => {
    requestAnimationFrame(() => {
      handleResize()
    })
  })
  if (props.visible) {
    initialized = true
    await refreshAll({ resetRetry: true })
    startRealtimeTask()
  }
})

onBeforeUnmount(() => {
  stopRealtimeTask()
  clearRetryTimer()
  if (zoomDebounceTimer) {
    window.clearTimeout(zoomDebounceTimer)
    zoomDebounceTimer = null
  }
  if (resizeObserver) {
    if (chartRef.value) {
      resizeObserver.unobserve(chartRef.value)
    }
    if (tableRef.value) {
      resizeObserver.unobserve(tableRef.value)
    }
    resizeObserver.disconnect()
    resizeObserver = null
  }
  window.removeEventListener('resize', handleResize)
  if (chart.value) {
    if (typeof chart.value?.off === 'function') {
      chart.value.off('datazoom', onDataZoom)
    }
    chart.value.dispose()
    chart.value = null
  }
})
</script>

<style scoped>
.history-tab {
  width: 100%;
  min-width: 0;
}

.toolbar {
  margin-bottom: 14px;
}

.fields-select {
  width: 320px;
  max-width: 100%;
}

.network-alert {
  margin-bottom: 12px;
}

.latest-panel {
  width: 100%;
  border: 1px solid var(--el-border-color-light, #ebeef5);
  border-radius: 10px;
  padding: 12px;
  margin-bottom: 12px;
}

.latest-empty {
  font-size: 13px;
  color: var(--el-text-color-secondary, #909399);
}

.latest-grid {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 10px;
}

.latest-item {
  border-radius: 8px;
  padding: 10px 12px;
  background: rgba(145, 158, 171, 0.12);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.field-name {
  font-size: 12px;
  color: var(--el-text-color-secondary, #6b7280);
}

.field-value {
  font-size: 18px;
  font-weight: 600;
  color: var(--el-text-color-primary, #111827);
}

.field-time {
  font-size: 12px;
  color: var(--el-text-color-secondary, #6b7280);
}

.chart {
  width: 100%;
  min-width: 0;
  height: clamp(360px, 56vh, 620px);
  border-radius: 10px;
  margin-bottom: 12px;
}

.range-indicator {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--el-text-color-secondary, #6b7280);
  margin: -6px 0 12px 0;
}
.range-label { opacity: 0.9 }
.range-sep { opacity: 0.7 }
.range-time { font-variant-numeric: tabular-nums; }

.history-table-panel {
  width: 100%;
  min-width: 0;
  border: 1px solid var(--el-border-color-light, #ebeef5);
  border-radius: 10px;
  padding: 12px;
}

.history-table-toolbar {
  width: 100%;
  display: flex;
  gap: 10px;
  margin-bottom: 10px;
}

.table-keyword {
  width: 320px;
  max-width: 100%;
}

.table-sorter {
  width: 160px;
}

.history-table-virtual {
  width: 100%;
  min-height: 360px;
  position: relative;
  margin-bottom: 8px;
}

.history-table-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: var(--el-text-color-secondary, #909399);
  pointer-events: none;
}

.table-time-cell {
  display: inline-block;
  width: 100%;
}

@media (max-width: 1366px) {
  .chart {
    height: clamp(320px, 50vh, 520px);
  }
}
</style>
