<template>
  <div>
    <el-page-header @back="goBack" :content="pageTitle" class="mb-4"/>
    <RuleEditorForm mode="edit" :rule-id="ruleId" @loaded="handleLoaded"/>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import RuleEditorForm from '../components/RuleEditorForm.vue'

const route = useRoute()
const router = useRouter()

const ruleId = computed(() => route.params.ruleId)
const ruleName = ref('')

const pageTitle = computed(() => {
  const name = ruleName.value ? ` – ${ruleName.value}` : ''
  return `编辑规则${name}`
})

const handleLoaded = ({ name }) => {
  ruleName.value = name || ''
}

const goBack = () => {
  ElMessageBox.confirm('返回列表将丢失未保存的更改，是否继续？', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(() => {
    router.push('/iot/rule/list')
  })
}

if (!ruleId.value) {
  router.replace('/404')
}
</script>

