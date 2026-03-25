<template>
  <div>
    <el-page-header @back="goBack" content="新增规则" class="mb-4"/>
    <RuleEditorForm mode="create"/>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import RuleEditorForm from '../components/RuleEditorForm.vue'

const router = useRouter()

const goBack = () => {
  ElMessageBox.confirm('返回列表将丢失未保存的更改，是否继续？', '提示', {
    confirmButtonText: '确定',
    cancelButtonText: '取消',
    type: 'warning'
  }).then(() => {
    router.push('/iot/rule/list')
  })
}
</script>

