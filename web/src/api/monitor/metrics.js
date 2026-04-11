import request from '@/utils/request'

export function getMetricsSnapshot() {
  return request({
    url: '/api/metrics/snapshot',
    method: 'get'
  })
}
