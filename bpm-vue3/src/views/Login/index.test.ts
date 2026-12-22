import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'

const push = vi.fn()
const login = vi.fn()
const messageSuccess = vi.fn()
const messageError = vi.fn()

vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('@/stores/auth', () => ({ useAuthStore: () => ({ login }) }))
vi.mock('naive-ui', () => ({
  useMessage: () => ({ success: messageSuccess, error: messageError }),
  NButton: { template: '<button><slot /></button>' },
  NCard: { template: '<div><slot /></div>', props: ['title'] },
  NForm: {
    template: '<form @submit="$emit(\'submit\', $event)"><slot /></form>',
    emits: ['submit']
  },
  NFormItem: { template: '<div><slot /></div>', props: ['label', 'path'] },
  NInput: {
    template: '<input :value="value" @input="$emit(\'update:value\', $event.target.value)" />',
    props: ['value'],
    emits: ['update:value']
  },
  NSpace: { template: '<div><slot /></div>' }
}))

import LoginView from './index.vue'
import { DEV_LOGIN_PASSWORD, DEV_LOGIN_USERNAME } from './constants'

describe('LoginView', () => {
  it('渲染用户名与密码输入框及登录按钮', () => {
    const wrapper = mount(LoginView)
    expect(wrapper.findAll('input')).toHaveLength(2)
    expect(wrapper.text()).toContain('登录')
  })

  it('开发环境预填默认账号密码（生产构建为空）', () => {
    const wrapper = mount(LoginView)
    const inputs = wrapper.findAll('input')
    // Vitest 默认 mode=test，import.meta.env.DEV 为 true，预填常量值
    expect(inputs[0].element.value).toBe(DEV_LOGIN_USERNAME)
    expect(inputs[1].element.value).toBe(DEV_LOGIN_PASSWORD)
  })

  it('登录成功后提示并跳转首页', async () => {
    login.mockResolvedValue({ success: true, message: '' })
    push.mockResolvedValue(undefined)
    const wrapper = mount(LoginView)

    await wrapper.find('form').trigger('submit')
    await flush()

    expect(login).toHaveBeenCalledWith(DEV_LOGIN_USERNAME, DEV_LOGIN_PASSWORD)
    expect(messageSuccess).toHaveBeenCalledWith('登录成功')
    expect(push).toHaveBeenCalledWith({ name: 'home' })
  })

  it('登录失败时展示错误且不跳转', async () => {
    login.mockResolvedValue({ success: false, message: '用户名或密码错误!' })
    push.mockClear()
    messageError.mockClear()
    const wrapper = mount(LoginView)

    await wrapper.find('form').trigger('submit')
    await flush()

    expect(messageError).toHaveBeenCalledWith('用户名或密码错误!', expect.objectContaining({ keepAliveOnHover: true }))
    expect(push).not.toHaveBeenCalled()
  })
})

function flush(): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, 0))
}
