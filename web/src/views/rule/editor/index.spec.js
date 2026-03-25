import { mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import RuleEditorForm from './components/RuleEditorForm.vue'
import { getProductTsl } from '@/api/product/productTsl'
import { addRule, getRule, validateRuleExpression } from '@/api/rule/rule'
import { getProduct, listProduct } from '@/api/product/product'
import { getRuleDraft, publishRuleDraft, saveRuleDraft } from '@/api/rule/ruleDraft'
import { ElMessage } from 'element-plus'

vi.mock('element-plus', () => ({
  ElMessage: {
    success: vi.fn(),
    error: vi.fn(),
    warning: vi.fn(),
    info: vi.fn()
  },
  ElMessageBox: {
    confirm: vi.fn(() => Promise.resolve())
  }
}))

vi.mock('@/api/product/productTsl', () => ({
  getProductTsl: vi.fn()
}))
vi.mock('@/api/rule/rule', () => ({
  addRule: vi.fn(),
  getRule: vi.fn(),
  validateRuleExpression: vi.fn()
}))
vi.mock('@/api/product/product', () => ({
  getProduct: vi.fn(),
  listProduct: vi.fn()
}))
vi.mock('@/api/rule/ruleDraft', () => ({
  getRuleDraft: vi.fn(),
  saveRuleDraft: vi.fn(),
  publishRuleDraft: vi.fn()
}))
vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal()
  return {
    ...actual,
    useRouter: () => ({ push: vi.fn(), replace: vi.fn() })
  }
})

describe('RuleEditorForm', () => {
  const flush = async () => {
    await Promise.resolve()
    await new Promise(resolve => setTimeout(resolve, 0))
    await Promise.resolve()
  }

  beforeEach(() => {
    vi.clearAllMocks()
    getProductTsl.mockResolvedValue({
      data: {
        tsl: {
          properties: [
            { identifier: 'temp', name: 'Temperature', dataType: { type: 'float', specs: { min: 0, max: 100 } } },
            { identifier: 'status', name: 'Status', dataType: { type: 'bool', specs: { 0: 'Off', 1: 'On' } } },
            { identifier: 'msg', name: 'Message', dataType: { type: 'text', specs: { length: 200 } } }
          ]
        }
      }
    })
    addRule.mockResolvedValue({ data: 99 })
    getRule.mockResolvedValue({ data: {} })
    validateRuleExpression.mockResolvedValue({ ok: true })
    listProduct.mockResolvedValue({ rows: [{ id: 1, name: 'Product A', productKey: 'pk-a' }] })
    getProduct.mockResolvedValue({ data: { id: 1, name: 'Product A', productKey: 'pk-a' } })
    getRuleDraft.mockResolvedValue({ data: null })
    saveRuleDraft.mockResolvedValue({ data: 1 })
    publishRuleDraft.mockResolvedValue({ code: 200 })
  })

  it('select product loads TSL and merges properties', async () => {
    const wrapper = mount(RuleEditorForm, {
      props: { mode: 'create' },
      global: {
        config: { compilerOptions: { isCustomElement: (tag) => tag.startsWith('el-') } },
        stubs: {
          ProductDeviceSelector: { template: '<div />' },
          draggable: { template: '<div><slot /></div>' }
        }
      }
    })

    await wrapper.vm.handleSelectorChange([{ type: 'product', id: 1, name: 'Product A', productKey: 'pk-a' }])
    await flush()

    expect(getProductTsl).toHaveBeenCalledWith(1)
    expect(wrapper.vm.properties.length).toBe(8)
  })

  it('create mode saveDraft only stores local draft', async () => {
    const wrapper = mount(RuleEditorForm, {
      props: { mode: 'create' },
      global: {
        config: { compilerOptions: { isCustomElement: (tag) => tag.startsWith('el-') } },
        stubs: {
          ProductDeviceSelector: { template: '<div />' },
          draggable: { template: '<div><slot /></div>' }
        }
      }
    })

    wrapper.vm.form.name = 'Test Rule'
    wrapper.vm.form.productId = 1
    wrapper.vm.form.productKey = 'pk-a'
    await wrapper.vm.saveDraft()
    await flush()

    expect(addRule).not.toHaveBeenCalled()
    expect(sessionStorage.getItem('ruleEditor:draft:create:new')).toBeTruthy()
  })

  it('publish validates expression then saves', async () => {
    const wrapper = mount(RuleEditorForm, {
      props: { mode: 'create' },
      global: {
        config: { compilerOptions: { isCustomElement: (tag) => tag.startsWith('el-') } },
        stubs: {
          ProductDeviceSelector: { template: '<div />' },
          draggable: { template: '<div><slot /></div>' }
        }
      }
    })

    wrapper.vm.form.name = 'Publish Rule'
    wrapper.vm.form.productId = 1
    wrapper.vm.form.productKey = 'pk-a'
    wrapper.vm.form.conditions = [{ id: 1, field: 'temp', op: '>', value: 50, dataType: 'float', specs: {} }]
    wrapper.vm.form.logical = 'AND'

    await wrapper.vm.publishRule()
    await flush()

    expect(validateRuleExpression).toHaveBeenCalled()
    expect(addRule).toHaveBeenCalled()
    const payload = addRule.mock.calls[0][0]
    expect(payload.productKey).toBe('pk-a')
    expect(payload.status).toBe('1')
    expect(payload.ruleExpression).toContain('temp > 50')
  })

  it('edit mode fetches rule and backfills form', async () => {
    getRule.mockResolvedValue({
      data: {
        ruleId: 123,
        ruleName: 'Old Rule',
        productKey: 'pk-a',
        deviceKey: 'dk-x',
        status: '1',
        priority: 2,
        ruleExpression: 'temp > 50',
        remark: JSON.stringify({ conditions: [{ id: 1, field: 'Temperature', op: '>', value: 50 }], description: 'desc' }),
        actionList: [{ actionType: 'log', actionParams: JSON.stringify({ message: 'hi' }) }]
      }
    })
    listProduct.mockResolvedValue({ rows: [{ id: 1, name: 'Product A', productKey: 'pk-a' }] })

    const wrapper = mount(RuleEditorForm, {
      props: { mode: 'edit', ruleId: 123 },
      global: {
        config: { compilerOptions: { isCustomElement: (tag) => tag.startsWith('el-') } },
        stubs: {
          ProductDeviceSelector: { template: '<div />' },
          draggable: { template: '<div><slot /></div>' }
        }
      }
    })
    await flush()

    expect(getRule).toHaveBeenCalledWith(123)
    expect(getRuleDraft).toHaveBeenCalledWith(123)
    expect(wrapper.vm.form.ruleId).toBe(123)
    expect(wrapper.vm.form.name).toBe('Old Rule')
    expect(wrapper.vm.form.description).toBe('desc')
    expect(wrapper.vm.form.priority).toBe(2)
    expect(wrapper.vm.form.conditions.length).toBe(1)
    expect(wrapper.vm.form.conditions[0].field).toBe('temp')
    expect(wrapper.vm.form.actions.length).toBe(1)
  })

  it('edit mode saveDraft persists remote draft but does not update rule', async () => {
    getRule.mockResolvedValue({
      data: {
        ruleId: 123,
        ruleName: 'Old Rule',
        productKey: 'pk-a',
        status: '1',
        priority: 0,
        ruleExpression: '',
        remark: JSON.stringify({ conditions: [], description: '' }),
        actionList: []
      }
    })
    listProduct.mockResolvedValue({ rows: [{ id: 1, name: 'Product A', productKey: 'pk-a' }] })

    const wrapper = mount(RuleEditorForm, {
      props: { mode: 'edit', ruleId: 123 },
      global: {
        config: { compilerOptions: { isCustomElement: (tag) => tag.startsWith('el-') } },
        stubs: {
          ProductDeviceSelector: { template: '<div />' },
          draggable: { template: '<div><slot /></div>' }
        }
      }
    })
    await flush()

    wrapper.vm.form.conditions = [{ id: 1, field: 'temp', op: '>', value: 50, dataType: 'float', specs: {} }]
    await wrapper.vm.saveDraft()
    await flush()

    expect(saveRuleDraft).toHaveBeenCalled()
    expect(publishRuleDraft).not.toHaveBeenCalled()
  })

  it('edit mode publishRule saves draft then publishes', async () => {
    getRule.mockResolvedValue({
      data: {
        ruleId: 123,
        ruleName: 'Old Rule',
        productKey: 'pk-a',
        status: '1',
        priority: 0,
        ruleExpression: '',
        remark: JSON.stringify({ conditions: [], description: '' }),
        actionList: []
      }
    })
    listProduct.mockResolvedValue({ rows: [{ id: 1, name: 'Product A', productKey: 'pk-a' }] })

    const wrapper = mount(RuleEditorForm, {
      props: { mode: 'edit', ruleId: 123 },
      global: {
        config: { compilerOptions: { isCustomElement: (tag) => tag.startsWith('el-') } },
        stubs: {
          ProductDeviceSelector: { template: '<div />' },
          draggable: { template: '<div><slot /></div>' }
        }
      }
    })
    await flush()

    wrapper.vm.form.conditions = [{ id: 1, field: 'temp', op: '>', value: 50, dataType: 'float', specs: {} }]
    await wrapper.vm.publishRule()
    await flush()

    expect(saveRuleDraft).toHaveBeenCalled()
    expect(publishRuleDraft).toHaveBeenCalledWith(123)
  })

  it('edit mode keeps user data on fetch failure', async () => {
    getRule.mockRejectedValue(new Error('boom'))
    const wrapper = mount(RuleEditorForm, {
      props: { mode: 'edit', ruleId: 999 },
      global: {
        config: { compilerOptions: { isCustomElement: (tag) => tag.startsWith('el-') } },
        stubs: {
          ProductDeviceSelector: { template: '<div />' },
          draggable: { template: '<div><slot /></div>' }
        }
      }
    })
    wrapper.vm.form.name = 'local'
    await flush()
    expect(ElMessage.error).toHaveBeenCalled()
    expect(wrapper.vm.form.name).toBe('local')
  })
})
