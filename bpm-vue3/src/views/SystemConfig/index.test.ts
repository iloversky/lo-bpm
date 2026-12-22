import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'

const getMock = vi.fn()
const postMock = vi.fn()
const putMock = vi.fn()
const delMock = vi.fn()

vi.mock('@/utils/request', () => ({
  get: (...args: unknown[]) => getMock(...args),
  post: (...args: unknown[]) => postMock(...args),
  put: (...args: unknown[]) => putMock(...args),
  del: (...args: unknown[]) => delMock(...args)
}))

import {
  createSystemCategory, deleteSystemCategory, ensureDefaultCalendar, getAgentConfig, getSystemGrants, getTodoConfig,
  listConfigItems, listIdentityCatalog, listProcessTemplateOptions, listSystemCategories,
  saveConfigItem, saveHolidaySource, saveSystemGrants, saveTodoConfig, syncHolidays,
  updateAdminSystem, updateSystemCategory
} from '@/api/systemConfig'

vi.mock('naive-ui', () => ({
  NAlert: { template: '<div><slot /></div>' },
  NButton: { template: '<button><slot /></button>' },
  NCard: { template: '<section><h3>{{ title }}</h3><slot /></section>', props: ['title'] },
  NDrawer: { template: '<div v-if="show" class="mock-drawer"><slot /></div>', props: ['show'] },
  NDrawerContent: { template: '<div><div class="drawer-title">{{ title }}</div><slot /><div class="drawer-footer"><slot name="footer" /></div></div>', props: ['title'] },
  NForm: { template: '<form><slot /></form>' },
  NFormItem: { template: '<div class="mock-form-item"><span class="form-label">{{ label }}</span><slot /></div>', props: ['label'] },
  NInput: { template: '<input />', props: ['value', 'placeholder', 'type', 'disabled'] },
  NPagination: { template: '<nav class="mock-pager">{{ itemCount }}</nav>', props: ['page', 'pageSize', 'itemCount'] },
  NRadioButton: { template: '<button type="button"><slot /></button>', props: ['value'] },
  NRadioGroup: { template: '<div class="mock-radio-group"><slot /></div>', props: ['value'] },
  NSelect: { template: '<select />', props: ['value', 'options', 'multiple', 'clearable', 'placeholder'] },
  NSpace: { template: '<div><slot /></div>' }
}))

import SystemConfigPage from './index.vue'

describe('systemConfig api', () => {
  beforeEach(() => {
    getMock.mockReset().mockResolvedValue([])
    postMock.mockReset().mockResolvedValue({})
    putMock.mockReset().mockResolvedValue({})
    delMock.mockReset().mockResolvedValue(true)
  })

  it('covers Q-19~Q-25 endpoints and methods', async () => {
    await listConfigItems({ configKey: 'k' })
    expect(getMock).toHaveBeenCalledWith('/api/admin/config-center/items', { configKey: 'k' })
    await saveConfigItem({ configKey: 'k', value: 'v' })
    expect(postMock).toHaveBeenCalledWith('/api/admin/config-center/items', { configKey: 'k', value: 'v' })
    await updateAdminSystem('SYS_1', { systemName: 'n' })
    expect(putMock).toHaveBeenCalledWith('/api/admin/systems/SYS_1', { systemName: 'n' })
    await ensureDefaultCalendar()
    expect(postMock).toHaveBeenCalledWith('/api/admin/timeout-config/default-calendar/ensure')
    await saveHolidaySource({ source: 'API' })
    expect(postMock).toHaveBeenCalledWith('/api/admin/timeout-config/holiday-source', { source: 'API' })
    await syncHolidays({ source: 'MANUAL' })
    expect(postMock).toHaveBeenCalledWith('/api/admin/timeout-config/holiday-sync', { source: 'MANUAL' })
    await getTodoConfig({ systemCode: 'S' })
    expect(getMock).toHaveBeenCalledWith('/api/admin/todo-integration/config', { systemCode: 'S' })
    await saveTodoConfig({ enabled: true })
    expect(postMock).toHaveBeenCalledWith('/api/admin/todo-integration/config', { enabled: true })
    await listIdentityCatalog()
    expect(getMock).toHaveBeenCalledWith('/api/admin/identity/interfaces/catalog')
    await getAgentConfig({ systemCode: 'S' })
    expect(getMock).toHaveBeenCalledWith('/api/admin/agent-config', { systemCode: 'S' })
    await listSystemCategories()
    expect(getMock).toHaveBeenCalledWith('/api/admin/system-categories')
    await createSystemCategory({ sysName: '订单', sysCode: 'ORDER' })
    expect(postMock).toHaveBeenCalledWith('/api/admin/system-categories', { sysName: '订单', sysCode: 'ORDER' })
    await updateSystemCategory('4', { sysName: '演示' })
    expect(putMock).toHaveBeenCalledWith('/api/admin/system-categories/4', { sysName: '演示' })
    await deleteSystemCategory('4')
    expect(delMock).toHaveBeenCalledWith('/api/admin/system-categories/4')
    await getSystemGrants('SYS_1')
    expect(getMock).toHaveBeenCalledWith('/api/admin/systems/SYS_1/grants')
    await saveSystemGrants('SYS_1', { categoryIds: ['4'], processKeys: [] })
    expect(putMock).toHaveBeenCalledWith('/api/admin/systems/SYS_1/grants', { categoryIds: ['4'], processKeys: [] })
    await listProcessTemplateOptions()
    expect(getMock).toHaveBeenCalledWith('/api/admin/resource-options/process-templates')
  })
})

const SYSTEM_TABS = [
  { tab: 'system-categories', title: '系统别管理', urls: ['/api/admin/system-categories'] },
  { tab: 'systems', title: '业务系统与凭证', urls: ['/api/admin/systems'] },
  { tab: 'config', title: '配置中心', urls: ['/api/admin/config-center/items', '/api/admin/config-center/audit'] },
  { tab: 'notify', title: '待办通知', urls: ['/api/admin/notify-config/templates', '/api/admin/notify-config/policy', '/api/admin/notify-config/logs'] },
  { tab: 'timeout', title: '超时与工作日历', urls: ['/api/admin/timeout-config/policy', '/api/admin/timeout-config/calendar-config'] },
  { tab: 'todo', title: '统一待办', urls: ['/api/admin/todo-integration/config', '/api/admin/todo-integration/monitor', '/api/admin/todo-integration/events'] },
  { tab: 'identity', title: '外部人员接口', urls: ['/api/admin/identity/interfaces/catalog', '/api/admin/identity/interfaces'] },
  { tab: 'agent', title: '代理配置', urls: ['/api/admin/agent-config', '/api/admin/agent-config/audit'] }
] as const

describe('SystemConfig page', () => {
  beforeEach(() => {
    getMock.mockReset().mockImplementation((url: string) => {
      if (url === '/api/admin/systems') return Promise.resolve([{ systemCode: 'S1', systemName: '演示系统', status: 'ENABLED' }])
      if (url === '/api/admin/identity/interfaces/catalog') return Promise.resolve([{ interfaceCode: 'USER_LOOKUP', name: '人员查询' }])
      return Promise.resolve([])
    })
    postMock.mockReset().mockResolvedValue({})
  })

  it('默认展示业务系统与凭证模块', async () => {
    const wrapper = mount(SystemConfigPage)
    await flushPromises()
    expect(wrapper.text()).toContain('系统设置 - 业务系统与凭证')
    expect(wrapper.text()).toContain('演示系统')
    expect(getMock.mock.calls.map((c) => String(c[0]))).toEqual(['/api/admin/systems'])
  })

  it.each(SYSTEM_TABS)('$tab 二级菜单仅渲染并加载当前模块', async ({ tab, title, urls }) => {
    const wrapper = mount(SystemConfigPage, { props: { tab } })
    await flushPromises()
    expect(wrapper.text()).toContain(`系统设置 - ${title}`)
    const calledUrls = getMock.mock.calls.map((c) => String(c[0]))
    expect(calledUrls.length).toBeGreaterThan(0)
    expect(calledUrls.every((url) => (urls as readonly string[]).includes(url))).toBe(true)
  })

  it('配置表单在右侧抽屉打开，开关使用启用/停用单选组并带字段标签', async () => {
    const wrapper = mount(SystemConfigPage)
    await flushPromises()
    expect(wrapper.find('.mock-drawer').exists()).toBe(false)
    const addBtn = wrapper.findAll('button').find((b) => b.text() === '新增业务系统')
    expect(addBtn).toBeTruthy()
    await addBtn!.trigger('click')
    const drawer = wrapper.find('.mock-drawer')
    expect(drawer.exists()).toBe(true)
    expect(drawer.text()).toContain('系统编码')
    expect(drawer.text()).toContain('授权引擎系统别')
    expect(drawer.text()).toContain('授权流程模板')
    expect(drawer.text()).toContain('允许的访问范围（Scopes）')
    expect(drawer.text()).toContain('启用状态')
    expect(drawer.text()).not.toContain('流程分类')
    expect(drawer.find('.mock-radio-group').text()).toContain('启用')
    expect(drawer.find('.mock-radio-group').text()).toContain('停用')
    expect(drawer.findAll('.form-label').length).toBeGreaterThanOrEqual(9)
  })

  it('系统别管理页展示列表并支持右抽屉注册', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === '/api/admin/system-categories') {
        return Promise.resolve([{ id: '4', sysCode: 'Demo', sysName: '演示', enabled: true }])
      }
      return Promise.resolve([])
    })
    const wrapper = mount(SystemConfigPage, { props: { tab: 'system-categories' } })
    await flushPromises()
    expect(wrapper.text()).toContain('系统设置 - 系统别管理')
    expect(wrapper.text()).toContain('Demo')
    await wrapper.findAll('button').find((b) => b.text() === '新增系统别')!.trigger('click')
    const drawer = wrapper.find('.mock-drawer')
    expect(drawer.exists()).toBe(true)
    expect(drawer.text()).toContain('系统别编码')
    expect(drawer.text()).toContain('启用状态')
  })

  it('配置中心枚举字段使用下拉选择并支持作用域筛选', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === '/api/admin/systems') return Promise.resolve([])
      return Promise.resolve([])
    })
    const wrapper = mount(SystemConfigPage, { props: { tab: 'config' } })
    await flushPromises()
    const addBtn = wrapper.findAll('button').find((b) => b.text() === '新增配置项')
    await addBtn!.trigger('click')
    const drawer = wrapper.find('.mock-drawer')
    expect(drawer.text()).toContain('作用域类型')
    expect(drawer.text()).toContain('值类型')
    expect(drawer.findAll('select').length).toBe(2)
  })

  it('列表数据超过一页时按分页截取并展示分页器', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === '/api/admin/systems') {
        return Promise.resolve(Array.from({ length: 15 }, (_, i) => ({
          systemCode: `S${i + 1}`, systemName: `系统-${i + 1}`, status: 'ENABLED'
        })))
      }
      return Promise.resolve([])
    })
    const wrapper = mount(SystemConfigPage)
    await flushPromises()
    expect(wrapper.text()).toContain('系统-1')
    expect(wrapper.text()).toContain('系统-10')
    expect(wrapper.text()).not.toContain('系统-11')
    expect(wrapper.find('.mock-pager').text()).toBe('15')
  })
})