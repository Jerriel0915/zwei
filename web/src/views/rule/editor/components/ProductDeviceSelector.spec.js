import { mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ProductDeviceSelector from './ProductDeviceSelector.vue'
import { listProduct } from '@/api/product/product'
import { listDevice } from '@/api/device/device'

vi.mock('@/api/product/product', () => ({
  listProduct: vi.fn()
}))
vi.mock('@/api/device/device', () => ({
  listDevice: vi.fn()
}))

describe('ProductDeviceSelector', () => {
  const flush = async () => {
    await Promise.resolve()
    await new Promise(resolve => setTimeout(resolve, 0))
    await Promise.resolve()
  }

  beforeEach(() => {
    vi.clearAllMocks()
    listProduct.mockResolvedValue({
      rows: [
        { id: 1, name: 'Product A', productKey: 'pk-a' },
        { id: 2, name: 'Product B', productKey: 'pk-b' }
      ]
    })
    listDevice.mockResolvedValue({
      rows: [
        { id: 101, name: 'Device X', productId: 1, deviceKey: 'dk-x' },
        { id: 102, name: 'Device Y', productId: 1, deviceKey: 'dk-y' },
        { id: 201, name: 'Device Z', productId: 2, deviceKey: 'dk-z' }
      ]
    })
  })

  it('loads data on mount and builds tree', async () => {
    const wrapper = mount(ProductDeviceSelector, {
      props: { modelValue: '', multiple: false },
      global: {
        stubs: {
          'el-tree-select': { template: '<div />' },
          'el-tag': { template: '<div />' }
        }
      }
    })
    await flush()

    expect(listProduct).toHaveBeenCalledWith({ pageSize: 1000 })
    expect(listDevice).toHaveBeenCalledWith({ pageSize: 1000 })

    expect(wrapper.vm.treeData).toHaveLength(2)
    expect(wrapper.vm.treeData[0].children).toHaveLength(2)
    expect(wrapper.vm.treeData[1].children).toHaveLength(1)
  })

  it('emits selected object on v-model change', async () => {
    const wrapper = mount(ProductDeviceSelector, {
      props: { modelValue: '', multiple: false },
      global: {
        stubs: {
          'el-tree-select': { template: '<div />' },
          'el-tag': { template: '<div />' }
        }
      }
    })
    await flush()

    await wrapper.setProps({ modelValue: 'product-1' })
    await flush()

    const changes = wrapper.emitted('change') || []
    const last = changes[changes.length - 1]?.[0] || []
    expect(last[0].type).toBe('product')
    expect(last[0].productKey).toBe('pk-a')

    await wrapper.setProps({ modelValue: 'device-101' })
    await flush()
    const changes2 = wrapper.emitted('change') || []
    const last2 = changes2[changes2.length - 1]?.[0] || []
    expect(last2[0].type).toBe('device')
    expect(last2[0].deviceKey).toBe('dk-x')
  })
})
