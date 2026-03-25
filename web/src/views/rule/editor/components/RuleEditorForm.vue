<template>
  <div class="rule-editor-container">
    <el-steps :active="activeStep" finish-status="success" align-center class="mb-8 step-indicator">
      <el-step title="基础信息" description="设置规则名称与对象"/>
      <el-step title="规则配置" description="配置触发条件与动作"/>
      <el-step title="确认发布" description="预览并发布规则"/>
    </el-steps>

    <div class="step-content">
      <div v-show="activeStep === 0">
        <el-card class="box-card" shadow="hover">
          <template #header>
            <div class="card-header">
              <span>基础信息</span>
            </div>
          </template>
          <el-form :model="form" ref="step1Form" :rules="rules" label-width="100px" label-position="left">
            <el-row :gutter="24">
              <el-col :span="12">
                <el-form-item label="规则名称" prop="name">
                  <el-input v-model="form.name" placeholder="请输入规则名称 (1-50字符)" maxlength="50" show-word-limit clearable/>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="产品/设备" prop="productId">
                  <ProductDeviceSelector v-model="selectorValue" :multiple="false" @change="handleSelectorChange"/>
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="24">
              <el-col :span="12">
                <el-form-item label="启用状态">
                  <el-switch v-model="form.enabled" active-text="启用" inactive-text="停用"/>
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="优先级" prop="priority">
                  <el-input-number v-model="form.priority" :min="0" :max="2" controls-position="right"/>
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="24">
              <el-col :span="24">
                <el-form-item label="描述" prop="description">
                  <el-input v-model="form.description" type="textarea" :rows="2" maxlength="200" show-word-limit/>
                </el-form-item>
              </el-col>
            </el-row>
            <el-row :gutter="24">
              <el-col :span="24">
                <el-alert title="注意：切换产品将重置触发条件" type="info" show-icon :closable="false"/>
              </el-col>
            </el-row>
          </el-form>
        </el-card>
      </div>

      <div v-show="activeStep === 1">
        <el-card class="box-card mb-4" shadow="hover">
          <template #header>
            <div class="card-header">
              <span>触发条件</span>
              <div class="header-actions">
                <el-radio-group v-model="form.logical" size="small">
                  <el-radio-button label="AND">满足所有 (AND)</el-radio-button>
                  <el-radio-button label="OR">满足任一 (OR)</el-radio-button>
                </el-radio-group>
                <el-button type="primary" size="small" icon="Plus" @click="addCondition" class="ml-2">
                  新增条件
                </el-button>
              </div>
            </div>
          </template>

          <div v-if="form.conditions.length === 0" class="empty-state">
            <el-empty description="暂无触发条件，请点击右上角新增" :image-size="60"/>
          </div>

          <draggable v-model="form.conditions" item-key="id" handle=".drag-handle" class="list-container" animation="200">
            <template #item="{ element, index }">
              <div class="list-item">
                <div class="drag-handle">
                  <el-icon>
                    <Rank/>
                  </el-icon>
                </div>
                <div class="item-content">
                  <el-row :gutter="12" align="middle">
                    <el-col :span="8">
                      <el-select
                          v-model="element.field"
                          placeholder="选择属性"
                          filterable
                          class="w-full"
                          @change="(val) => handleFieldChange(val, element)"
                      >
                        <el-option v-for="p in properties" :key="p.identifier" :label="p.name" :value="p.identifier">
                          <span style="float: left">{{ p.name }}</span>
                          <span style="float: right; color: var(--el-text-color-secondary); font-size: 12px">{{ p.identifier }}</span>
                        </el-option>
                      </el-select>
                    </el-col>
                    <el-col :span="4">
                      <el-select v-model="element.op" placeholder="运算符" class="w-full">
                        <el-option v-for="op in getOperators(element.dataType)" :key="op.value" :label="op.label" :value="op.value"/>
                      </el-select>
                    </el-col>
                    <el-col :span="10">
                      <el-input v-if="['empty','not_empty'].includes(element.op)" model-value="无需输入" disabled class="w-full"/>
                      <el-input-number
                          v-else-if="['int','float','double','long'].includes(element.dataType)"
                          v-model="element.value"
                          class="w-full"
                          :min="element.specs?.min !== undefined ? Number(element.specs.min) : undefined"
                          :max="element.specs?.max !== undefined ? Number(element.specs.max) : undefined"
                          :step="element.specs?.step !== undefined ? Number(element.specs.step) : 1"
                          controls-position="right"
                      />
                      <el-date-picker
                          v-else-if="element.dataType === 'date'"
                          v-model="element.value"
                          class="w-full"
                          type="datetime"
                          value-format="YYYY-MM-DD HH:mm:ss"
                          placeholder="选择时间"
                      />
                      <el-select
                          v-else-if="['bool','enum'].includes(element.dataType)"
                          v-model="element.value"
                          class="w-full"
                          placeholder="请选择"
                          filterable
                          clearable
                      >
                        <el-option v-for="opt in getEnumOptions(element)" :key="String(opt.value)" :label="opt.label" :value="opt.value"/>
                      </el-select>
                      <el-input v-else v-model="element.value" class="w-full" placeholder="输入值" clearable/>
                    </el-col>
                    <el-col :span="2" class="text-right">
                      <el-button type="danger" icon="Delete" circle plain size="small" @click="removeCondition(index)"/>
                    </el-col>
                  </el-row>
                  <div v-if="conditionErrors[index]" class="condition-error">
                    {{ conditionErrors[index] }}
                  </div>
                </div>
              </div>
            </template>
          </draggable>

          <div class="expr-preview mt-4">
            <div class="label">表达式预览：</div>
            <el-input :model-value="previewExpression" readonly placeholder="自动生成的 Aviator 表达式">
              <template #append>
                <el-button icon="VideoPlay" @click="buildExpression">生成</el-button>
              </template>
            </el-input>
          </div>
        </el-card>

        <el-card class="box-card mb-4" shadow="hover">
          <template #header>
            <div class="card-header">
              <span>执行动作</span>
              <el-button type="primary" size="small" icon="Plus" @click="addAction">
                新增动作
              </el-button>
            </div>
          </template>

          <div v-if="form.actions.length === 0" class="empty-state">
            <el-empty description="暂无执行动作" :image-size="60"/>
          </div>

          <draggable v-model="form.actions" item-key="id" handle=".drag-handle" class="list-container" animation="200">
            <template #item="{ element, index }">
              <div class="list-item">
                <div class="drag-handle">
                  <el-icon>
                    <Rank/>
                  </el-icon>
                </div>
                <div class="item-content">
                  <el-row :gutter="12" align="middle">
                    <el-col :span="5">
                      <el-select v-model="element.type" placeholder="动作类型" class="w-full">
                        <el-option v-for="a in actionTypes" :key="a.value" :label="a.label" :value="a.value"/>
                      </el-select>
                    </el-col>

                    <el-col :span="17">
                      <div v-if="element.type === 'service'" class="flex gap-2">
                        <el-select v-model="element.serviceName" placeholder="选择服务" class="flex-1" filterable allow-create default-first-option>
                          <el-option label="重启设备" value="reboot"/>
                          <el-option label="开启" value="turnOn"/>
                          <el-option label="关闭" value="turnOff"/>
                        </el-select>
                        <el-input v-model="element.payload" placeholder='{"param": "value"}' class="flex-1"/>
                      </div>
                      <div v-else-if="element.type === 'alert'" class="flex gap-2">
                        <el-select v-model="element.level" placeholder="级别" style="width: 120px">
                          <el-option label="INFO" value="INFO"/>
                          <el-option label="WARN" value="WARN"/>
                          <el-option label="ERROR" value="ERROR"/>
                        </el-select>
                        <el-input v-model="element.message" placeholder="告警内容" class="flex-1"/>
                      </div>
                      <div v-else class="flex gap-2">
                        <el-input v-model="element.message" placeholder="日志内容" class="flex-1"/>
                      </div>
                    </el-col>

                    <el-col :span="2" class="text-right">
                      <el-button type="danger" icon="Delete" circle plain size="small" @click="removeAction(index)"/>
                    </el-col>
                  </el-row>
                </div>
              </div>
            </template>
          </draggable>
        </el-card>
      </div>

      <div v-show="activeStep === 2">
        <el-card class="box-card" shadow="hover">
          <template #header>
            <div class="card-header">
              <span>规则预览</span>
            </div>
          </template>
          <el-descriptions title="基本信息" :column="2" border>
            <el-descriptions-item label="规则名称">{{ form.name }}</el-descriptions-item>
            <el-descriptions-item label="关联产品">{{ form.productName || form.productKey }}</el-descriptions-item>
            <el-descriptions-item label="触发逻辑">{{ form.logical }}</el-descriptions-item>
            <el-descriptions-item label="状态">{{ form.enabled ? '启用' : '停用' }}</el-descriptions-item>
          </el-descriptions>

          <div class="mt-4">
            <div class="font-bold mb-2">Aviator 表达式</div>
            <el-input type="textarea" :rows="3" v-model="form.ruleExpression" readonly/>
          </div>

          <div class="mt-4">
            <div class="font-bold mb-2">执行动作 ({{ form.actions.length }})</div>
            <ul class="pl-5">
              <li v-for="(action, idx) in form.actions" :key="idx">
                {{ action.type }} - {{ action.message || action.serviceName }}
              </li>
            </ul>
          </div>
        </el-card>
      </div>
    </div>

    <div class="footer-bar">
      <div class="left-info">
        <span v-if="draftState === 'dirty'" class="draft-state">草稿未保存</span>
        <span v-else-if="draftState === 'saved'" class="draft-state">草稿已保存</span>
        <span v-else-if="draftState === 'clean'" class="draft-state">与生效一致</span>
        <span v-if="lastSavedTime" class="save-time">
          <el-icon><Clock/></el-icon> 上次保存: {{ lastSavedTime }}
        </span>
      </div>
      <div class="right-actions">
        <el-button v-if="activeStep > 0" @click="prevStep">上一步</el-button>
        <el-button v-if="activeStep < 2" type="primary" @click="nextStep">下一步</el-button>
        <el-button v-if="activeStep === 2" type="success" @click="publishRule" :loading="loading.save">
          {{ props.mode === 'edit' ? '发布草稿' : '发布规则' }}
        </el-button>
        <el-button @click="saveDraft" :loading="loading.save" plain>
          {{ props.mode === 'edit' ? '保存草稿' : '保存本地草稿' }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onBeforeUnmount, onMounted } from 'vue'
import { Clock, Rank } from '@element-plus/icons-vue'
import draggable from 'vuedraggable'
import ProductDeviceSelector from './ProductDeviceSelector.vue'
import { useRuleForm } from '../hooks/useRuleForm'

const props = defineProps({
  mode: { type: String, required: true },
  ruleId: { type: [String, Number], default: undefined }
})

const emit = defineEmits(['loaded'])

const {
  activeStep,
  step1Form,
  lastSavedTime,
  form,
  rules,
  selectorValue,
  properties,
  conditionErrors,
  loading,
  actionTypes,
  draftState,
  nextStep,
  prevStep,
  handleSelectorChange,
  addCondition,
  removeCondition,
  handleFieldChange,
  addAction,
  removeAction,
  getOperators,
  getEnumOptions,
  previewExpression,
  buildExpression,
  saveDraft,
  publishRule,
  initCreate,
  initEdit,
  dispose
} = useRuleForm({ mode: props.mode, ruleId: props.ruleId })

const init = async () => {
  if (props.mode === 'edit') {
    await initEdit()
    emit('loaded', { name: form.value.name })
  } else {
    await initCreate()
  }
}

onMounted(() => {
  init()
})

onBeforeUnmount(() => {
  dispose()
})
</script>

<style scoped lang="scss">
@use "../styles/variables.scss" as *;

.rule-editor-container {
  padding: $spacing-large;
  background-color: #f5f7fa;
  min-height: 100vh;
  padding-bottom: 80px;
}

.step-indicator {
  max-width: 800px;
  margin: 0 auto 32px;
}

.step-content {
  max-width: 1000px;
  margin: 0 auto;
}

.box-card {
  border-radius: $border-radius-base;

  :deep(.el-card__header) {
    padding: $spacing-medium $spacing-large;
    border-bottom: 1px solid $border-color-base;
  }

  :deep(.el-card__body) {
    padding: $spacing-large;
  }
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: bold;
  font-size: $font-size-large;
  color: $text-color-primary;
}

.list-container {
  display: flex;
  flex-direction: column;
  gap: $spacing-medium;
}

.list-item {
  display: flex;
  align-items: center;
  background: #fff;
  border: 1px solid $border-color-base;
  border-radius: $border-radius-base;
  padding: $spacing-medium;
  transition: all 0.3s;

  &:hover {
    box-shadow: $box-shadow-base;
    border-color: $primary-color;
  }

  .drag-handle {
    cursor: move;
    padding: 0 $spacing-medium;
    color: $text-color-secondary;
    display: flex;
    align-items: center;

    &:hover {
      color: $primary-color;
    }
  }

  .item-content {
    flex: 1;
  }
}

.condition-error {
  margin-top: 8px;
  color: var(--el-color-danger);
  font-size: 12px;
}

.empty-state {
  padding: 40px 0;
  text-align: center;
}

.footer-bar {
  position: fixed;
  bottom: 0;
  left: 0;
  right: 0;
  background: #fff;
  padding: 16px 24px;
  box-shadow: 0 -2px 10px rgba(0, 0, 0, 0.05);
  display: flex;
  justify-content: space-between;
  align-items: center;
  z-index: 999;
}

.w-full {
  width: 100%;
}

.flex {
  display: flex;
}

.gap-2 {
  gap: 8px;
}

.flex-1 {
  flex: 1;
}

.ml-2 {
  margin-left: 8px;
}

.mb-4 {
  margin-bottom: 16px;
}

.mb-8 {
  margin-bottom: 32px;
}

.mt-4 {
  margin-top: 16px;
}

.pl-5 {
  padding-left: 20px;
}

.font-bold {
  font-weight: bold;
}

.text-right {
  text-align: right;
}

.save-time {
  display: flex;
  align-items: center;
  gap: 4px;
  color: #909399;
  font-size: 12px;
}

.draft-state {
  color: #606266;
  font-size: 12px;
  margin-right: 12px;
}
</style>
