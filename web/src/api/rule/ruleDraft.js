import request from '@/utils/request'

export function getRuleDraft(ruleId) {
  return request({
    url: `/iot/rule/draft/${ruleId}`,
    method: 'get'
  })
}

export function saveRuleDraft(ruleId, data) {
  return request({
    url: `/iot/rule/draft/${ruleId}`,
    method: 'post',
    data
  })
}

export function deleteRuleDraft(ruleId) {
  return request({
    url: `/iot/rule/draft/${ruleId}`,
    method: 'delete'
  })
}

export function publishRuleDraft(ruleId) {
  return request({
    url: `/iot/rule/draft/${ruleId}/publish`,
    method: 'post'
  })
}

