import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'

const push = vi.fn()
const logout = vi.fn()
const currentPath = vi.fn(() => '/home')
const currentName = vi.fn(() => 'home')
const username = vi.fn(() => '')

vi.mock('vue-router', () => ({
  useRouter: () => ({ push }),
  useRoute: () => ({
    get path() {
      return currentPath()
    },
    get name() {
      return currentName()
    }
  }),
  RouterLink: { name: 'RouterLink', template: '<a><slot /></a>', props: ['to'] }
}))
vi.mock('@/stores/auth', () => ({
  useAuthStore: () => ({ logout, get username() { return username() } })
}))
vi.mock('naive-ui', () => ({
  NButton: { template: '<button><slot /></button>' },
  NBreadcrumb: { template: '<div><slot /></div>' },
  NBreadcrumbItem: { template: '<span><slot /></span>' },
  NDropdown: {
    name: 'NDropdown',
    template: '<div class="n-dropdown"><slot /></div>',
    props: ['options', 'trigger', 'placement'],
    emits: ['select']
  },
  NLayout: { template: '<div><slot /></div>' },
  NLayoutContent: { template: '<div><slot /></div>' },
  NLayoutHeader: { template: '<div><slot /></div>' },
  NLayoutSider: { template: '<div><slot /></div>' },
  NMenu: {
    name: 'NMenu',
    template: '<div class="n-menu"><slot /></div>',
    props: ['value', 'options', 'defaultExpandedKeys'],
    emits: ['update:value']
  }
}))

import MainLayout from './MainLayout.vue'
import { useTheme } from '@/theme/useTheme'

function flush(): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

function mountLayout() {
  return mount(MainLayout, {
    global: {
      stubs: {
        RouterView: { template: '<div class="router-view" />' },
        RouterLink: { template: '<a><slot /></a>' }
      }
    }
  })
}

describe('MainLayout', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    currentPath.mockReturnValue('/home')
    currentName.mockReturnValue('home')
    username.mockReturnValue('')
    push.mockResolvedValue(undefined)
    logout.mockResolvedValue(undefined)
    // 主题为模块级单例：每个用例前恢复默认「跟随系统」，避免用例间串扰
    useTheme().setPreference('system')
  })

  it('渲染品牌、菜单标题与退出按钮', () => {
    const wrapper = mountLayout()
    const text = wrapper.text()
    // U-20：品牌区改为「BPM + 渐变 WorkFlow」两段
    expect(text).toContain('BPM')
    expect(text).toContain('WorkFlow')
    expect(text).toContain('WorkFlow 流程管理')
    expect(text).toContain('退出登录')
    expect(text).toContain('工作台')
  })

  it('用户名存在时展示在顶栏', () => {
    username.mockReturnValue('admin')
    const wrapper = mountLayout()
    expect(wrapper.text()).toContain('admin')
  })

  it('选择菜单项跳转到对应路径', async () => {
    const wrapper = mountLayout()
    const menu = wrapper.findComponent({ name: 'NMenu' })
    menu.vm.$emit('update:value', 'model-manage')
    await flush()
    expect(push).toHaveBeenCalledWith({ path: '/model-manage' })
  })

  it('任务中心分组包含 5 个二级菜单并默认收起', () => {
    const wrapper = mountLayout()
    const menu = wrapper.findComponent({ name: 'NMenu' })
    const options = menu.props('options') as Array<{
      key: string
      label: string
      children?: Array<{ key: string; label: string }>
    }>
    const taskGroup = options.find((item) => item.key === 'task-manage')
    expect(taskGroup?.label).toBe('任务中心')
    expect(taskGroup?.children?.map((item) => item.label)).toEqual([
      '我的发起',
      '我的待办',
      '我的已办',
      '我的待阅',
      '我的已阅'
    ])
    expect(menu.props('defaultExpandedKeys')).not.toContain('task-manage')
  })

  it('系统设置分组位于菜单最后，包含 8 个二级菜单并默认收起', () => {
    const wrapper = mountLayout()
    const menu = wrapper.findComponent({ name: 'NMenu' })
    const options = menu.props('options') as Array<{
      key: string
      label: string
      children?: Array<{ key: string; label: string }>
    }>
    expect(options[options.length - 1].label).toBe('系统设置')
    const systemGroup = options.find((item) => item.key === 'system-settings')
    expect(systemGroup?.label).toBe('系统设置')
    expect(systemGroup?.children?.map((item) => item.label)).toEqual([
      '系统注册',
      '系统接入',
      '消息通知',
      '超时配置',
      '待办推送',
      '人员组织接口',
      '待办代理',
      '参数配置'
    ])
    expect(menu.props('defaultExpandedKeys')).not.toContain('system-settings')
  })

  it('选择系统设置二级菜单跳转并在面包屑展示二级标题', async () => {
    const wrapper = mountLayout()
    const menu = wrapper.findComponent({ name: 'NMenu' })
    menu.vm.$emit('update:value', 'system-config-notify')
    await flush()
    expect(push).toHaveBeenCalledWith({ path: '/system-config/notify' })
    currentPath.mockReturnValue('/system-config/notify')
    currentName.mockReturnValue('system-config-notify')
    const activeWrapper = mountLayout()
    expect(activeWrapper.findComponent({ name: 'NMenu' }).props('value')).toBe('system-config-notify')
    expect(activeWrapper.text()).toContain('消息通知')
  })

  it('选择任务中心二级菜单跳转到对应路径', async () => {
    const wrapper = mountLayout()
    const menu = wrapper.findComponent({ name: 'NMenu' })
    menu.vm.$emit('update:value', 'task-todo')
    await flush()
    expect(push).toHaveBeenCalledWith({ path: '/task/todo' })
  })

  it('停留在任务中心二级页面时高亮对应菜单并在面包屑展示二级标题', () => {
    currentPath.mockReturnValue('/task/read-todo')
    currentName.mockReturnValue('task-read-todo')
    const wrapper = mountLayout()
    const menu = wrapper.findComponent({ name: 'NMenu' })
    expect(menu.props('value')).toBe('task-read-todo')
    expect(wrapper.text()).toContain('我的待阅')
  })

  it('顶栏展示主题切换入口，默认跟随系统', () => {
    const wrapper = mountLayout()
    const trigger = wrapper.find('[data-theme-switch]')
    expect(trigger.exists()).toBe(true)
    expect(trigger.text()).toContain('主题：跟随系统（深色）')
    const dropdown = wrapper.findComponent({ name: 'NDropdown' })
    const options = dropdown.props('options') as Array<{ key: string; label: string }>
    expect(options.map((item) => item.key)).toEqual(['system', 'light', 'dark'])
  })

  it('选择亮色后写入偏好并同步全站 data-theme', async () => {
    const wrapper = mountLayout()
    const dropdown = wrapper.findComponent({ name: 'NDropdown' })
    dropdown.vm.$emit('select', 'light')
    await flush()
    expect(document.documentElement.dataset.theme).toBe('light')
    expect(window.localStorage.getItem('bpmwf.theme')).toBe('light')
    expect(wrapper.find('[data-theme-switch]').text()).toContain('主题：亮色')
  })

  it('选择深色后同步全站 data-theme', async () => {
    const wrapper = mountLayout()
    const dropdown = wrapper.findComponent({ name: 'NDropdown' })
    dropdown.vm.$emit('select', 'dark')
    await flush()
    expect(document.documentElement.dataset.theme).toBe('dark')
    expect(window.localStorage.getItem('bpmwf.theme')).toBe('dark')
    expect(wrapper.find('[data-theme-switch]').text()).toContain('主题：深色')
  })

  it('退出登录调用 logout 并跳转登录页', async () => {
    const wrapper = mountLayout()
    const button = wrapper.findAll('button').find((b) => b.text().includes('退出登录'))
    expect(button).toBeDefined()
    await button!.trigger('click')
    await flush()
    expect(logout).toHaveBeenCalledTimes(1)
    expect(push).toHaveBeenCalledWith({ path: '/login' })
  })
})
