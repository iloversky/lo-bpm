import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { DESIGNER_MESSAGE_SOURCE, IFRAME_EVENT } from '@/utils/compat'
import { clearSessionTimeoutHandler, setSessionTimeoutHandler } from '@/utils/request'
import { setDesignerRollout } from '@/utils/designerRollout'

const push = vi.fn()
const replace = vi.fn()
const messageSuccess = vi.fn()
const messageError = vi.fn()
const messageWarning = vi.fn()
let query: Record<string, unknown> = { modelId: '41' }

vi.mock('vue-router', () => ({
  useRoute: () => ({ query }),
  useRouter: () => ({ push, replace })
}))

vi.mock('naive-ui', () => ({
  useMessage: () => ({ success: messageSuccess, error: messageError, warning: messageWarning }),
  NButton: {
    template: '<button class="n-button"><slot /></button>'
  },
  NSpace: { template: '<div class="n-space"><slot /></div>' }
}))

import Designer from './index.vue'

async function mountDesigner() {
  const wrapper = mount(Designer, { attachTo: document.body })
  await wrapper.vm.$nextTick()
  return wrapper
}

function dispatchDesignerMessage(data: unknown, options: { origin?: string } = {}) {
  const iframe = document.body.querySelector('iframe') as HTMLIFrameElement | null
  const event = new MessageEvent('message', {
    data,
    origin: options.origin ?? window.location.origin,
    source: (iframe?.contentWindow ?? null) as MessageEventSource | null
  })
  window.dispatchEvent(event)
}

describe('DesignerView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    clearSessionTimeoutHandler()
    document.body.innerHTML = ''
    // 既有用例验证经典版 iframe 能力，统一置于回滚模式；只读退场拦截另测
    setDesignerRollout('legacy')
  })

  afterEach(() => {
    setDesignerRollout(null)
  })

  it('iframe src 指向同域 /modeler?modelId=xxx', async () => {
    query = { modelId: '41' }
    const wrapper = await mountDesigner()
    expect(wrapper.find('iframe').attributes('src')).toBe('/modeler?modelId=41')
    wrapper.unmount()
  })

  it('modelId 做 URL 编码，避免特殊字符', async () => {
    query = { modelId: 'a b&c' }
    const wrapper = await mountDesigner()
    expect(wrapper.find('iframe').attributes('src')).toBe('/modeler?modelId=a%20b%26c')
    wrapper.unmount()
  })

  it('iframe 带沙箱属性隔离，返回按钮回列表', async () => {
    query = { modelId: '41' }
    const wrapper = await mountDesigner()
    const iframe = wrapper.find('iframe')
    expect(iframe.attributes('sandbox')).toContain('allow-scripts')
    expect(iframe.attributes('sandbox')).toContain('allow-same-origin')

    await wrapper.find('.n-button').trigger('click')
    expect(push).toHaveBeenCalledWith({ path: '/model-manage' })
    wrapper.unmount()
  })

  it('mode=view 时 iframe 指向只读页 /modeler2?modelId=xxx 并标注只读', async () => {
    query = { modelId: '41', mode: 'view' }
    const wrapper = await mountDesigner()
    expect(wrapper.find('iframe').attributes('src')).toBe('/modeler2?modelId=41')
    expect(wrapper.find('.designer-mode').text()).toBe('查看流程图（只读）')
    wrapper.unmount()
  })

  it('mode=trace 时指向 /showInstModeler.html 并携带 procInstId:modelId', async () => {
    query = { modelId: '41', mode: 'trace', procInstId: '7' }
    const wrapper = await mountDesigner()
    expect(wrapper.find('iframe').attributes('src')).toBe(
      '/showInstModeler.html?modelIdAndInstId=7%3A41'
    )
    expect(wrapper.find('.designer-mode').text()).toBe('流程实例追踪（只读）')
    wrapper.unmount()
  })

  it('mode=trace 时返回按钮回到流程实例列表（T-25）', async () => {
    query = { modelId: '41', mode: 'trace', procInstId: '7' }
    const wrapper = await mountDesigner()

    await wrapper.find('.n-button').trigger('click')

    expect(push).toHaveBeenCalledWith({ path: '/proc-inst-manage' })
    wrapper.unmount()
  })

  it('未传 mode 或非 view/trace 时仍指向编辑页 /modeler', async () => {
    query = { modelId: '41', mode: 'other' }
    const wrapper = await mountDesigner()
    expect(wrapper.find('iframe').attributes('src')).toBe('/modeler?modelId=41')
    expect(wrapper.find('.designer-mode').text()).toBe('流程设计器')
    wrapper.unmount()
  })

  it('收到 model-saved 消息提示保存成功', async () => {
    query = { modelId: '41' }
    const wrapper = await mountDesigner()
    dispatchDesignerMessage({
      source: DESIGNER_MESSAGE_SOURCE,
      event: IFRAME_EVENT.MODEL_SAVED,
      payload: { modelId: '41', name: '报销流程' }
    })
    expect(messageSuccess).toHaveBeenCalledWith('保存成功：报销流程')
    wrapper.unmount()
  })

  it('收到 editor-error 消息显示错误，收到 editor-close 返回列表', async () => {
    query = { modelId: '41' }
    const wrapper = await mountDesigner()
    dispatchDesignerMessage({
      source: DESIGNER_MESSAGE_SOURCE,
      event: IFRAME_EVENT.EDITOR_ERROR,
      payload: { message: '流程定义xml有错：根节点缺失' }
    })
    expect(messageError).toHaveBeenCalledWith('流程定义xml有错：根节点缺失', expect.objectContaining({ keepAliveOnHover: true }))

    dispatchDesignerMessage({
      source: DESIGNER_MESSAGE_SOURCE,
      event: IFRAME_EVENT.EDITOR_CLOSE,
      payload: {}
    })
    expect(push).toHaveBeenCalledWith({ path: '/model-manage' })
    wrapper.unmount()
  })

  it('mode=trace 收到 editor-close 时返回流程实例列表', async () => {
    query = { modelId: '41', mode: 'trace', procInstId: '7' }
    const wrapper = await mountDesigner()
    dispatchDesignerMessage({
      source: DESIGNER_MESSAGE_SOURCE,
      event: IFRAME_EVENT.EDITOR_CLOSE,
      payload: {}
    })
    expect(push).toHaveBeenCalledWith({ path: '/proc-inst-manage' })
    wrapper.unmount()
  })

  it('收到 session-expired 消息时提示并触发统一会话过期处理器', async () => {
    const handler = vi.fn()
    setSessionTimeoutHandler(handler)
    query = { modelId: '41' }
    const wrapper = await mountDesigner()
    dispatchDesignerMessage({
      source: DESIGNER_MESSAGE_SOURCE,
      event: IFRAME_EVENT.SESSION_EXPIRED,
      payload: {}
    })
    expect(messageWarning).toHaveBeenCalledWith('登录已过期，请重新登录')
    expect(handler).toHaveBeenCalledTimes(1)
    wrapper.unmount()
    clearSessionTimeoutHandler()
  })

  it('忽略跨域或非 iframe 来源的消息', async () => {
    query = { modelId: '41' }
    const wrapper = await mountDesigner()
    dispatchDesignerMessage(
      {
        source: DESIGNER_MESSAGE_SOURCE,
        event: IFRAME_EVENT.EDITOR_CLOSE,
        payload: {}
      },
      { origin: 'http://evil.example' }
    )
    expect(push).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})

describe('DesignerView 经典版退场（P4 D-26）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    document.body.innerHTML = ''
  })

  afterEach(() => {
    setDesignerRollout(null)
  })

  it('默认 v2：经典版编辑态提示只读并隐藏 iframe，可切换只读查看', async () => {
    setDesignerRollout(null)
    query = { modelId: '41' }
    const wrapper = await mountDesigner()
    expect(wrapper.find('.designer-classic-tag').text()).toContain('经典版设计器')
    expect(wrapper.find('.designer-classic-blocked').exists()).toBe(true)
    expect(wrapper.find('iframe').exists()).toBe(false)
    const viewBtn = wrapper.findAll('.n-button').find((b) => b.text().includes('只读查看流程图'))
    await viewBtn!.trigger('click')
    expect(replace).toHaveBeenCalledWith({ name: 'designer', query: { mode: 'view', modelId: '41' } })
    wrapper.unmount()
  })

  it('默认 v2：经典版 view 只读态仍可用 iframe，并带经典版标识', async () => {
    setDesignerRollout(null)
    query = { modelId: '41', mode: 'view' }
    const wrapper = await mountDesigner()
    expect(wrapper.find('.designer-classic-blocked').exists()).toBe(false)
    expect(wrapper.find('iframe').attributes('src')).toBe('/modeler2?modelId=41')
    wrapper.unmount()
  })
})
