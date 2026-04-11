<template>
  <div class="app-container dashboard-container">
    <el-row :gutter="12" class="dashboard-topbar">
      <el-col :xs="24" :sm="24" :md="12" :lg="14">
        <el-space wrap>
          <el-tag :type="connected ? 'success' : 'warning'">{{ connected ? 'WS已连接' : 'WS未连接' }}</el-tag>
          <el-button size="small" icon="Refresh" @click="refresh">刷新全部</el-button>
          <el-popover placement="bottom" trigger="click" width="300">
            <template #reference>
              <el-button size="small" icon="SetUp">阈值配置</el-button>
            </template>
            <el-form label-width="120px">
              <el-form-item label="内存红线(%)">
                <el-input-number v-model="memoryThreshold" :min="1" :max="100" />
              </el-form-item>
            </el-form>
          </el-popover>
        </el-space>
      </el-col>
      <el-col :xs="24" :sm="24" :md="12" :lg="10" class="dashboard-visibility">
        <el-space wrap>
          <el-checkbox v-for="card in cards" :key="card.key" v-model="card.visible">{{ card.name }}</el-checkbox>
        </el-space>
      </el-col>
    </el-row>

    <el-row :gutter="12">
      <el-col v-if="showCard('connection')" :xs="24" :sm="12" :md="12" :lg="6">
        <el-card ref="connectionCard" class="dashboard-card">
          <template #header>
            <div class="card-header">
              <span>设备连接数</span>
              <el-space>
                <el-button link icon="Refresh" @click="refresh"></el-button>
                <el-button link icon="FullScreen" @click="toggleFullscreen('connectionCard')"></el-button>
              </el-space>
            </div>
          </template>
          <div class="metric-line">在线：{{ formatNumber(metricData?.deviceConnection?.online) }}</div>
          <div class="metric-line">离线：{{ formatNumber(metricData?.deviceConnection?.offline) }}</div>
          <div class="metric-line">总数：{{ formatNumber(metricData?.deviceConnection?.total) }}</div>
        </el-card>
      </el-col>

      <el-col v-if="showCard('report')" :xs="24" :sm="12" :md="12" :lg="6">
        <el-card ref="reportCard" class="dashboard-card">
          <template #header>
            <div class="card-header">
              <span>上报数据</span>
              <el-space>
                <el-button link icon="Refresh" @click="refresh"></el-button>
                <el-button link icon="FullScreen" @click="toggleFullscreen('reportCard')"></el-button>
              </el-space>
            </div>
          </template>
          <div class="metric-line">今日累计：{{ formatUnit(metricData?.dataReport?.todayTotal) }}</div>
          <div class="metric-line">每秒速率：{{ Number(metricData?.dataReport?.perSecondRate || 0).toFixed(2) }}/s</div>
          <div class="metric-line">环比昨日：{{ ((metricData?.dataReport?.dayOverDayRatio || 0) * 100).toFixed(2) }}%</div>
        </el-card>
      </el-col>

      <el-col v-if="showCard('memory')" :xs="24" :sm="24" :md="12" :lg="6">
        <el-card ref="memoryCard" class="dashboard-card">
          <template #header>
            <div class="card-header">
              <span>内存占用</span>
              <el-space>
                <el-button link icon="Refresh" @click="refresh"></el-button>
                <el-button link icon="FullScreen" @click="toggleFullscreen('memoryCard')"></el-button>
              </el-space>
            </div>
          </template>
          <div :class="['metric-line', memoryDanger ? 'danger' : '']">使用率：{{ Number(metricData?.memory?.usagePercent || 0).toFixed(2) }}%</div>
          <div class="metric-line">总内存：{{ formatUnit(metricData?.memory?.totalMemory, 'B') }}</div>
          <div class="metric-line">已用内存：{{ formatUnit(metricData?.memory?.usedMemory, 'B') }}</div>
          <div ref="memoryChartRef" class="mini-chart"></div>
        </el-card>
      </el-col>

      <el-col v-if="showCard('rule')" :xs="24" :sm="24" :md="12" :lg="6">
        <el-card ref="ruleCard" class="dashboard-card">
          <template #header>
            <div class="card-header">
              <span>规则引擎</span>
              <el-space>
                <el-button link icon="Refresh" @click="refresh"></el-button>
                <el-button link icon="FullScreen" @click="toggleFullscreen('ruleCard')"></el-button>
              </el-space>
            </div>
          </template>
          <div class="metric-line">触发总数：{{ formatNumber(metricData?.ruleEngine?.triggerTotal) }}</div>
          <div class="metric-line">成功数：{{ formatNumber(metricData?.ruleEngine?.successTotal) }}</div>
          <div class="metric-line">失败数：{{ formatNumber(metricData?.ruleEngine?.failTotal) }}</div>
          <div ref="ruleChartRef" class="mini-chart"></div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup name="MonitorDashboard">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { ElNotification } from 'element-plus'
import { getMetricsSnapshot } from '@/api/monitor/metrics'
import { useMetric } from '@/hooks/useMetric'
import { formatNumber, formatUnit } from '@/utils/metric'
import useSettingsStore from '@/store/modules/settings'

const settingsStore = useSettingsStore()
const memoryThreshold = ref(80)
const alertShown = ref(false)
const memoryChartRef = ref(null)
const ruleChartRef = ref(null)
const memoryChart = ref(null)
const ruleChart = ref(null)
const connectionCard = ref(null)
const reportCard = ref(null)
const memoryCard = ref(null)
const ruleCard = ref(null)
const cards = ref([
  { key: 'connection', name: '设备连接', visible: true },
  { key: 'report', name: '上报数据', visible: true },
  { key: 'memory', name: '内存占用', visible: true },
  { key: 'rule', name: '规则引擎', visible: true }
])

const wsUrl = computed(() => {
  if (import.meta.env.DEV) {
    return `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.hostname}:8080/ws/metrics`
  }
  return `${window.location.protocol === 'https:' ? 'wss' : 'ws'}://${window.location.host}/ws/metrics`
})

const { data: metricData, connected, refresh } = useMetric({
  fetcher: getMetricsSnapshot,
  wsUrl: wsUrl.value,
  interval: 5000
})

const memoryDanger = computed(() => Number(metricData.value?.memory?.usagePercent || 0) > Number(memoryThreshold.value))

function showCard(key) {
  const item = cards.value.find((card) => card.key === key)
  return !!item?.visible
}

function toggleFullscreen(cardRefName) {
  const map = { connectionCard, reportCard, memoryCard, ruleCard }
  const el = map[cardRefName]?.value?.$el
  if (el && el.requestFullscreen) {
    el.requestFullscreen()
  }
}

function renderCharts() {
  if (showCard('memory') && memoryChartRef.value) {
    if (!memoryChart.value) {
      memoryChart.value = echarts.init(memoryChartRef.value, settingsStore.isDark ? 'dark' : undefined)
    }
    memoryChart.value.setOption({
      tooltip: { trigger: 'axis' },
      xAxis: { type: 'time' },
      yAxis: {
        type: 'value',
        min: 0,
        max: 100
      },
      series: [{
        type: 'line',
        smooth: true,
        data: (metricData.value?.memory?.trend || []).map((item) => [item.timestamp, item.value]),
        markLine: {
          symbol: 'none',
          data: [{ yAxis: memoryThreshold.value }]
        }
      }]
    }, true)
  }
  if (showCard('rule') && ruleChartRef.value) {
    if (!ruleChart.value) {
      ruleChart.value = echarts.init(ruleChartRef.value, settingsStore.isDark ? 'dark' : undefined)
    }
    ruleChart.value.setOption({
      tooltip: { trigger: 'axis' },
      xAxis: { type: 'time' },
      yAxis: { type: 'value' },
      series: [{
        type: 'line',
        smooth: true,
        data: (metricData.value?.ruleEngine?.triggerRateTrend || []).map((item) => [item.timestamp, item.value])
      }]
    }, true)
  }
}

watch(metricData, async () => {
  await nextTick()
  renderCharts()
  if (memoryDanger.value && !alertShown.value) {
    ElNotification({
      title: '阈值告警',
      message: `内存使用率已超过 ${memoryThreshold.value}%`,
      type: 'error'
    })
    alertShown.value = true
  }
  if (!memoryDanger.value) {
    alertShown.value = false
  }
}, { deep: true })

watch(() => settingsStore.isDark, async () => {
  if (memoryChart.value) {
    memoryChart.value.dispose()
    memoryChart.value = null
  }
  if (ruleChart.value) {
    ruleChart.value.dispose()
    ruleChart.value = null
  }
  await nextTick()
  renderCharts()
})

onBeforeUnmount(() => {
  if (memoryChart.value) {
    memoryChart.value.dispose()
    memoryChart.value = null
  }
  if (ruleChart.value) {
    ruleChart.value.dispose()
    ruleChart.value = null
  }
})
</script>

<style scoped>
.dashboard-container {
  min-height: calc(100vh - 120px);
}

.dashboard-topbar {
  margin-bottom: 12px;
}

.dashboard-visibility {
  display: flex;
  justify-content: flex-end;
}

.dashboard-card {
  margin-bottom: 12px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.metric-line {
  margin-bottom: 8px;
  line-height: 24px;
}

.danger {
  color: #f56c6c;
  font-weight: 600;
}

.mini-chart {
  width: 100%;
  height: 180px;
}
</style>
