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
  createSystemCategory, deleteSystemCategory, ensureDefaultCalendar, getAgentConfig, getNotifyChannelSettings,
  getSystemGrants, getTodoConfig,
  listConfigItems, listConfigKeys, listIdentityCatalog, listProcessTemplateOptions, listSystemCategories,
  saveConfigItem, saveHolidaySource, saveNotifyChannelSettings, saveSystemGrants, saveTodoConfig, syncHolidays,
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
  NInput: { name: 'NInput', template: '<input :value="value" />', props: ['value', 'placeholder', 'type', 'disabled'] },
  NPagination: { template: '<nav class="mock-pager">{{ itemCount }}</nav>', props: ['page', 'pageSize', 'itemCount'] },
  NRadioButton: { template: '<button type="button"><slot /></button>', props: ['value'] },
  NRadioGroup: { template: '<div class="mock-radio-group"><slot /></div>', props: ['value'] },
  NSelect: { name: 'NSelect', template: '<select />', props: ['value', 'options', 'multiple', 'clearable', 'placeholder'] },
  NSpace: { template: '<div><slot /></div>' },
  NSwitch: { name: 'NSwitch', template: '<button type="button" :aria-checked="value" @click="$emit(\'update:value\', !value)"></button>', props: ['value'] }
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
    await listConfigKeys()
    expect(getMock).toHaveBeenCalledWith('/api/admin/config-center/keys')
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
    await getNotifyChannelSettings()
    expect(getMock).toHaveBeenCalledWith('/api/admin/notify-config/channel-settings')
    await saveNotifyChannelSettings({ email: { host: 'smtp.example.com' } })
    expect(putMock).toHaveBeenCalledWith('/api/admin/notify-config/channel-settings', { email: { host: 'smtp.example.com' } })
  })
})

const SYSTEM_TABS = [
  { tab: 'system-categories', title: '系统注册', urls: ['/api/admin/system-categories'] },
  { tab: 'systems', title: '系统接入', urls: ['/api/admin/system-categories', '/api/admin/systems'] },
  { tab: 'config', title: '参数配置', urls: ['/api/admin/system-categories', '/api/admin/config-center/keys', '/api/admin/config-center/items', '/api/admin/config-center/audit'] },
  { tab: 'notify', title: '消息通知', urls: ['/api/admin/system-categories', '/api/admin/notify-config/channel-settings', '/api/admin/notify-config/templates', '/api/admin/notify-config/policy', '/api/admin/notify-config/policies', '/api/admin/notify-config/logs'] },
  { tab: 'timeout', title: '超时配置', urls: ['/api/admin/system-categories', '/api/admin/resource-options/process-templates', '/api/admin/timeout-config/policies', '/api/admin/timeout-config/calendar-config'] },
  { tab: 'todo', title: '待办推送', urls: ['/api/admin/system-categories', '/api/admin/todo-integration/config', '/api/admin/todo-integration/monitor', '/api/admin/todo-integration/events'] },
  { tab: 'identity', title: '人员组织接口', urls: ['/api/admin/system-categories', '/api/admin/identity/interfaces/catalog', '/api/admin/identity/interfaces'] },
  { tab: 'agent', title: '待办代理', urls: ['/api/admin/system-categories', '/api/admin/agent-config', '/api/admin/agent-config/audit'] }
] as const

const CONFIG_KEYS = [
  {
    configKey: 'auth.rateLimitPerMinute', label: '业务系统 API 限流（每分钟请求数）', valueType: 'NUMBER',
    scopeTypes: ['GLOBAL', 'SYSTEM'], ownerMenu: '参数配置', editableInConfigCenter: true,
    defaultValue: '600', description: '限制单个业务系统每分钟调用接口次数'
  },
  {
    configKey: 'notify.retry.max', label: '通知最大重试次数', valueType: 'NUMBER',
    scopeTypes: ['GLOBAL', 'SYSTEM', 'PROCESS', 'NODE'], ownerMenu: '消息通知 → 通知策略',
    editableInConfigCenter: false, defaultValue: '3', description: '通知失败后的最大重试次数'
  }
]

describe('SystemConfig page', () => {
  beforeEach(() => {
    getMock.mockReset().mockImplementation((url: string) => {
      if (url === '/api/admin/system-categories') return Promise.resolve([{ id: '4', sysCode: 'Demo', sysName: '演示', enabled: true }])
      if (url === '/api/admin/config-center/keys') return Promise.resolve(CONFIG_KEYS)
      if (url === '/api/admin/systems') return Promise.resolve([{ systemCode: 'Demo', systemName: '演示系统', status: 'ENABLED' }])
      if (url === '/api/admin/identity/interfaces/catalog') return Promise.resolve([{ interfaceCode: 'USER_LOOKUP', name: '人员查询' }])
      if (url === '/api/admin/timeout-config/calendar-config') return Promise.resolve({
        calendar: {
          calendarCode: 'DEFAULT', scope: 'GLOBAL', name: '默认工作日历', version: 1, workdays: '1,2,3,4,5',
          morningStart: '09:00', morningEnd: '12:00', afternoonStart: '13:00', afternoonEnd: '18:00',
          holidays: ['2026-10-01'], extraWorkdays: ['2026-10-10']
        },
        holidaySource: 'MANUAL', holidayApiUrl: ''
      })
      if (url === '/api/admin/timeout-config/policies') return Promise.resolve([])
      return Promise.resolve([])
    })
    postMock.mockReset().mockResolvedValue({})
    putMock.mockReset().mockResolvedValue({})
  })

  it('默认展示系统接入模块', async () => {
    const wrapper = mount(SystemConfigPage)
    await flushPromises()
    expect(wrapper.text()).toContain('系统设置 - 系统接入')
    expect(wrapper.text()).toContain('演示系统')
    expect(getMock.mock.calls.map((c) => String(c[0]))).toEqual(['/api/admin/system-categories', '/api/admin/systems'])
  })

  it('系统接入的系统编码只能从系统注册中选择并自动带出名称', async () => {
    const wrapper = mount(SystemConfigPage, { props: { tab: 'systems' } })
    await flushPromises()
    const addBtn = wrapper.findAll('button').find((b) => b.text() === '接入系统')
    expect(addBtn).toBeTruthy()
    await addBtn!.trigger('click')
    await flushPromises()
    const drawer = wrapper.find('.mock-drawer')
    const selects = drawer.findAllComponents({ name: 'NSelect' })
    const codeOptions = selects[0].props('options') as Array<{ value: string; label: string }>
    expect(codeOptions.map((o) => o.value)).toEqual(['Demo'])
    expect(codeOptions[0].label).toContain('演示')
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
    const addBtn = wrapper.findAll('button').find((b) => b.text() === '接入系统')
    expect(addBtn).toBeTruthy()
    await addBtn!.trigger('click')
    await flushPromises()
    const drawer = wrapper.find('.mock-drawer')
    expect(drawer.exists()).toBe(true)
    expect(drawer.text()).toContain('系统编码')
    expect(drawer.text()).toContain('授权系统范围')
    expect(drawer.text()).toContain('授权流程模板')
    expect(drawer.text()).toContain('允许的访问范围（Scopes）')
    expect(drawer.text()).toContain('启用状态')
    expect(drawer.text()).not.toContain('流程分类')
    expect(drawer.find('.mock-radio-group').text()).toContain('启用')
    expect(drawer.find('.mock-radio-group').text()).toContain('停用')
    expect(drawer.findAll('.form-label').length).toBeGreaterThanOrEqual(9)
  })

  it('消息通知展示全局通知渠道配置，不提供作用域选择并保存配置', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === '/api/admin/system-categories') {
        return Promise.resolve([{ id: '4', sysCode: 'Demo', sysName: '演示', enabled: true }])
      }
      if (url === '/api/admin/notify-config/channel-settings') {
        return Promise.resolve({
          scopeType: 'GLOBAL',
          email: {
            host: 'smtp.example.com', port: 587, username: 'bpm@example.com', passwordConfigured: true,
            from: 'noreply@example.com', sslEnabled: false, starttlsEnabled: true, configured: true
          },
          dingtalk: {
            webhook: 'https://oapi.dingtalk.com/robot/send?access_token=abc',
            secretConfigured: true, configured: true
          }
        })
      }
      return Promise.resolve([])
    })
    putMock.mockResolvedValue({
      email: { host: 'smtp.example.com', port: 587, configured: true, passwordConfigured: true },
      dingtalk: { webhook: 'https://oapi.dingtalk.com/robot/send?access_token=abc', configured: true }
    })
    const wrapper = mount(SystemConfigPage, { props: { tab: 'notify' } })
    await flushPromises()
    expect(wrapper.findAll('.notify-main-tab').map((b) => b.text())).toEqual(['通知模板', '通知策略', '通知渠道', '发送日志'])
    await wrapper.findAll('.notify-main-tab').find((b) => b.text() === '通知渠道')!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('全局共用一套')
    expect(wrapper.text()).toContain('邮件通知（SMTP）')
    expect(wrapper.text()).toContain('钉钉群机器人')
    expect(wrapper.text()).toContain('已配置')
    const inputs = wrapper.findAllComponents({ name: 'NInput' })
    expect(inputs.some((input: any) => input.props('value') === 'smtp.example.com')).toBe(true)
    await wrapper.findAll('button').find((b) => b.text() === '保存渠道配置')!.trigger('click')
    await flushPromises()
    expect(putMock).toHaveBeenCalledWith('/api/admin/notify-config/channel-settings', {
      email: {
        host: 'smtp.example.com', port: 587, username: 'bpm@example.com',
        from: 'noreply@example.com', sslEnabled: false, starttlsEnabled: true
      },
      dingtalk: { webhook: 'https://oapi.dingtalk.com/robot/send?access_token=abc' }
    })
  })

  it('通知模板使用固定模板类型下拉，不再手填模板编码', async () => {
    const wrapper = mount(SystemConfigPage, { props: { tab: 'notify' } })
    await flushPromises()
    const addBtn = wrapper.findAll('button').find((b) => b.text() === '新增通知模板')
    expect(addBtn).toBeTruthy()
    await addBtn!.trigger('click')
    const drawer = wrapper.find('.mock-drawer')
    expect(drawer.exists()).toBe(true)
    expect(drawer.text()).toContain('模板类型')
    const selects = drawer.findAllComponents({ name: 'NSelect' })
    const systemSelect = selects[0]
    expect((systemSelect.props('options') as Array<{ value: string }>).map((o) => o.value)).toEqual(['GLOBAL', 'Demo'])
    const typeSelect = selects.find((select: any) =>
      (select.props('options') as Array<{ value: string }>).some((o) => o.value === 'TODO_NOTIFY')
    )
    expect(typeSelect).toBeTruthy()
    const options = typeSelect!.props('options') as Array<{ value: string }>
    expect(options.map((o) => o.value)).toEqual([
      'TODO_NOTIFY', 'TIMEOUT_REMIND', 'TIMEOUT_ESCALATE', 'TIMEOUT_AUTO_PASS'
    ])
  })

  it('超时配置页包含超时策略与工作日历两个内层Tab', async () => {
    const wrapper = mount(SystemConfigPage, { props: { tab: 'timeout' } })
    await flushPromises()
    expect(wrapper.text()).toContain('超时配置')
    expect(wrapper.findAll('.timeout-filter-bar').length).toBe(1)
    const calendarBtn = wrapper.findAll('button').find((b) => b.text().trim() === '工作日历')
    expect(calendarBtn).toBeTruthy()
    await calendarBtn!.trigger('click')
    await flushPromises()
    expect(wrapper.find('.cal-grid').exists()).toBe(true)
    expect(wrapper.text()).toContain('节假日与调休明细')
  })

  it('系统注册页展示列表并支持右抽屉注册', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === '/api/admin/system-categories') {
        return Promise.resolve([{ id: '4', sysCode: 'Demo', sysName: '演示', enabled: true }])
      }
      return Promise.resolve([])
    })
    const wrapper = mount(SystemConfigPage, { props: { tab: 'system-categories' } })
    await flushPromises()
    expect(wrapper.text()).toContain('系统设置 - 系统注册')
    expect(wrapper.text()).toContain('Demo')
    await wrapper.findAll('button').find((b) => b.text() === '注册系统')!.trigger('click')
    const drawer = wrapper.find('.mock-drawer')
    expect(drawer.exists()).toBe(true)
    expect(drawer.text()).toContain('系统编码')
    expect(drawer.text()).toContain('启用状态')
  })

  it('参数配置 Key 只能从系统支持的通用参数中选择', async () => {
    const wrapper = mount(SystemConfigPage, { props: { tab: 'config' } })
    await flushPromises()
    const addBtn = wrapper.findAll('button').find((b) => b.text() === '新增配置项')
    await addBtn!.trigger('click')
    const drawer = wrapper.find('.mock-drawer')
    expect(drawer.text()).toContain('作用域类型')
    expect(drawer.text()).toContain('配置 Key')
    expect(drawer.text()).toContain('值类型')
    const selects = drawer.findAllComponents({ name: 'NSelect' })
    expect(selects.length).toBe(3)
    const keyOptions = selects[1].props('options') as Array<{ value: string }>
    expect(keyOptions.map((o) => o.value)).toEqual(['auth.rateLimitPerMinute'])
    const scopeOptions = selects[0].props('options') as Array<{ value: string }>
    expect(scopeOptions.map((o) => o.value)).toEqual(['GLOBAL', 'SYSTEM'])
  })

  it('系统接入的授权流程模板按所选授权系统过滤', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === '/api/admin/system-categories') {
        return Promise.resolve([
          { id: '4', sysCode: 'Demo', sysName: '演示', enabled: true },
          { id: '5', sysCode: 'Order', sysName: '订单', enabled: true }
        ])
      }
      if (url === '/api/admin/systems') return Promise.resolve([])
      if (url === '/api/admin/resource-options/process-templates') {
        return Promise.resolve([
          { processKey: 'leave_apply', processName: '请假申请', systemId: '4', version: 1 },
          { processKey: 'order_apply', processName: '订单申请', systemId: '5', version: 1 }
        ])
      }
      return Promise.resolve([])
    })
    const wrapper = mount(SystemConfigPage, { props: { tab: 'systems' } })
    await flushPromises()
    await wrapper.findAll('button').find((b) => b.text() === '接入系统')!.trigger('click')
    await flushPromises()
    const drawer = wrapper.find('.mock-drawer')
    const selects = drawer.findAllComponents({ name: 'NSelect' })
    const categorySelect = selects.find((select: any) =>
      (select.props('options') as Array<{ value: string }>).some((o) => o.value === '4')
    )
    expect(categorySelect).toBeTruthy()
    categorySelect!.vm.$emit('update:value', ['4'])
    await flushPromises()
    const processSelect = drawer.findAllComponents({ name: 'NSelect' }).find((select: any) =>
      (select.props('options') as Array<{ value: string }>).some((o) => o.value === 'leave_apply')
    )
    expect(processSelect).toBeTruthy()
    expect((processSelect!.props('options') as Array<{ value: string }>).map((o) => o.value)).toEqual(['leave_apply'])
  })

  it('系统接入提供获取 Token 与调用业务接口的接入示例', async () => {
    const wrapper = mount(SystemConfigPage, { props: { tab: 'systems' } })
    await flushPromises()
    await wrapper.findAll('button').find((b) => b.text() === '接入示例')!.trigger('click')
    await flushPromises()
    const drawer = wrapper.find('.mock-drawer')
    expect(drawer.text()).toContain('接入示例 - Demo')
    expect(drawer.text()).toContain('POST /api/v1/auth/token')
    expect(drawer.text()).toContain('appSecret')
    expect(drawer.text()).toContain('tokenType')
    await drawer.findAll('button').find((b) => b.text() === '2. 查询待办')!.trigger('click')
    await flushPromises()
    expect(drawer.text()).toContain('/api/v1/flow/tasks')
    expect(drawer.text()).toContain('Authorization: Bearer <accessToken>')
    expect(drawer.text()).toContain('procInstId')
  })

  it('Token 列表将已过有效期的 ACTIVE Token 展示为已过期', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === '/api/admin/system-categories') {
        return Promise.resolve([{ id: '4', sysCode: 'Demo', sysName: '演示', enabled: true }])
      }
      if (url === '/api/admin/systems') {
        return Promise.resolve([{ systemCode: 'Demo', systemName: '演示系统', status: 'ENABLED', appKey: 'ak_demo' }])
      }
      if (url === '/api/admin/systems/Demo/tokens') {
        return Promise.resolve([{ tokenId: 'T1', tokenType: 'ACCESS', tokenPrefix: 'bpm_at_x', scopes: '*', status: 'ACTIVE', expiresAt: 1 }])
      }
      return Promise.resolve([])
    })
    const wrapper = mount(SystemConfigPage, { props: { tab: 'systems' } })
    await flushPromises()
    await wrapper.findAll('button').find((b) => b.text() === 'Token')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('.mock-drawer').text()).toContain('EXPIRED（已过期）')
  })

  it('参数配置选择 SYSTEM 作用域时只能从系统注册中选择系统编码', async () => {
    const wrapper = mount(SystemConfigPage, { props: { tab: 'config' } })
    await flushPromises()
    await wrapper.findAll('button').find((b) => b.text() === '新增配置项')!.trigger('click')
    const drawer = wrapper.find('.mock-drawer')
    const scopeTypeSelect = drawer.findAllComponents({ name: 'NSelect' })[0]
    scopeTypeSelect.vm.$emit('update:value', 'SYSTEM')
    await flushPromises()
    const selects = drawer.findAllComponents({ name: 'NSelect' })
    const scopeKeySelect = selects.find((select: any) =>
      (select.props('options') as Array<{ value: string }>).some((o) => o.value === 'Demo')
    )
    expect(scopeKeySelect).toBeTruthy()
    expect((scopeKeySelect!.props('options') as Array<{ value: string }>).map((o) => o.value)).toEqual(['Demo'])
  })

  it('参数配置列表中专项 Key 只读并提示到专项菜单维护', async () => {
    getMock.mockImplementation((url: string) => {
      if (url === '/api/admin/config-center/keys') return Promise.resolve(CONFIG_KEYS)
      if (url === '/api/admin/config-center/items') {
        return Promise.resolve([
          { id: '1', scopeType: 'GLOBAL', scopeKey: 'GLOBAL', configKey: 'auth.rateLimitPerMinute', value: '600', valueType: 'NUMBER', version: 1, enabled: true },
          { id: '2', scopeType: 'GLOBAL', scopeKey: 'GLOBAL', configKey: 'notify.retry.max', value: '3', valueType: 'NUMBER', version: 1, enabled: true }
        ])
      }
      return Promise.resolve([])
    })
    const wrapper = mount(SystemConfigPage, { props: { tab: 'config' } })
    await flushPromises()
    expect(wrapper.text()).toContain('专项菜单维护：消息通知 → 通知策略')
    const editButtons = wrapper.findAll('button').filter((b) => b.text() === '编辑')
    expect(editButtons.length).toBe(1)
  })

  it('参数配置查询区保留作用域类型并删除作用域键，配置 Key 支持模糊查询', async () => {
    const wrapper = mount(SystemConfigPage, { props: { tab: 'config' } })
    await flushPromises()
    expect(wrapper.text()).toContain('作用域类型')
    expect(wrapper.text()).not.toContain('作用域键')
    expect(wrapper.text()).toContain('配置 Key')
    getMock.mockClear()
    await wrapper.findAll('button').find((b) => b.text() === '查询')!.trigger('click')
    await flushPromises()
    expect(getMock).toHaveBeenCalledWith('/api/admin/config-center/items', { scopeType: '', configKey: '' })
    expect(getMock).toHaveBeenCalledWith('/api/admin/config-center/audit', { scopeType: '', configKey: '', limit: 50 })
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