import { beforeEach, describe, expect, it, vi } from 'vitest'

const listProcessDefs = vi.fn()
const startProc = vi.fn()

vi.mock('@/api/task', () => ({
  listProcessDefs: (...args: unknown[]) => listProcessDefs(...args),
  startProc: (...args: unknown[]) => startProc(...args)
}))

import {
  DEFAULT_DEFS_ERROR,
  DEFAULT_START_ERROR,
  NO_PROCESS_DEFS_ERROR,
  processDefsToOptions,
  useTaskStart
} from './useTaskStart'

const ok = (data: unknown = null) => ({ ok: true, data, count: 0, message: '' })
const fail = (message: string) => ({ ok: false, data: null, count: 0, message })

describe('processDefsToOptions', () => {
  it('映射 key/名称/版本，缺名称用 key 兜底，缺版本不拼版本号，同 key 去重', () => {
    expect(
      processDefsToOptions([
        { key: 'PROC_DEMO', name: '测试流程demo', version: 1 },
        { key: 'PROC_DEMO', name: '重复', version: 2 },
        { key: 'PROC_LEAVE', name: '', version: '3' },
        { key: 'PROC_RAW', name: null, version: null },
        { key: '  ', name: '无key' }
      ])
    ).toEqual([
      { label: '测试流程demo（v1）', value: 'PROC_DEMO' },
      { label: 'PROC_LEAVE（v3）', value: 'PROC_LEAVE' },
      { label: 'PROC_RAW', value: 'PROC_RAW' }
    ])
  })

  it('空值/非数组输入返回空数组', () => {
    expect(processDefsToOptions([])).toEqual([])
    expect(processDefsToOptions(null as unknown as [])).toEqual([])
  })
})

describe('useTaskStart（U-12 启动流程）', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('loadProcessDefs 成功：填充流程列表与下拉项并清理错误', async () => {
    listProcessDefs.mockResolvedValue(
      ok([{ key: 'PROC_DEMO', name: '测试流程demo', version: 1 }])
    )
    const s = useTaskStart()
    await s.loadProcessDefs()

    expect(s.loadingDefs.value).toBe(false)
    expect(s.defsError.value).toBeNull()
    expect(s.processOptions.value).toEqual([{ label: '测试流程demo（v1）', value: 'PROC_DEMO' }])
  })

  it('loadProcessDefs 失败：透传中文错误；异常转兜底；空列表给“暂无可发起”提示', async () => {
    const s = useTaskStart()
    listProcessDefs.mockResolvedValueOnce(fail('查询可发起流程定义失败'))
    await s.loadProcessDefs()
    expect(s.defsError.value).toBe('查询可发起流程定义失败')

    listProcessDefs.mockResolvedValueOnce(ok([]))
    await s.loadProcessDefs()
    expect(s.defsError.value).toBe(NO_PROCESS_DEFS_ERROR)

    listProcessDefs.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '' })
    await s.loadProcessDefs()
    expect(s.defsError.value).toBe(DEFAULT_DEFS_ERROR)

    listProcessDefs.mockRejectedValueOnce(new Error('网络异常'))
    await s.loadProcessDefs()
    expect(s.defsError.value).toBe('网络异常')
  })

  it('start 成功：传流程 key/busKey/去空格的变量对象，返回 true', async () => {
    startProc.mockResolvedValue(ok({ procInstId: '25099' }))
    const s = useTaskStart()

    const okResult = await s.start({
      procDefKey: ' PROC_DEMO ',
      busKey: ' BX-001 ',
      variables: { nextUser: ' ADMIN ', ' dept ': ' 研发部 ', empty: '  ' }
    })

    expect(okResult).toBe(true)
    expect(startProc).toHaveBeenCalledWith({
      procDefId: 'PROC_DEMO',
      busKey: 'BX-001',
      variables: { nextUser: 'ADMIN', dept: '研发部', empty: '' }
    })
    expect(s.startError.value).toBeNull()
    expect(s.starting.value).toBe(false)
  })

  it('start 本地校验：流程必选、业务单号必填，不发请求', async () => {
    const s = useTaskStart()
    expect(await s.start({ procDefKey: '  ', busKey: 'BX', variables: {} })).toBe(false)
    expect(s.startError.value).toBe('请选择要启动的流程')

    expect(await s.start({ procDefKey: 'PROC_DEMO', busKey: '  ', variables: {} })).toBe(false)
    expect(s.startError.value).toBe('请填写业务单号')
    expect(startProc).not.toHaveBeenCalled()
  })

  it('start 业务失败/异常：写入中文错误并返回 false，兜底默认文案', async () => {
    const s = useTaskStart()
    startProc.mockResolvedValueOnce(fail('Unknown property used in expression: ${nextUser}'))
    expect(await s.start({ procDefKey: 'PROC_DEMO', busKey: 'BX', variables: {} })).toBe(false)
    expect(s.startError.value).toBe('Unknown property used in expression: ${nextUser}')

    startProc.mockResolvedValueOnce({ ok: false, data: null, count: 0, message: '' })
    await s.start({ procDefKey: 'PROC_DEMO', busKey: 'BX', variables: {} })
    expect(s.startError.value).toBe(DEFAULT_START_ERROR)

    startProc.mockRejectedValueOnce(new Error('请求超时，请稍后重试'))
    expect(await s.start({ procDefKey: 'PROC_DEMO', busKey: 'BX', variables: {} })).toBe(false)
    expect(s.startError.value).toBe('请求超时，请稍后重试')

    startProc.mockRejectedValueOnce('boom')
    await s.start({ procDefKey: 'PROC_DEMO', busKey: 'BX', variables: {} })
    expect(s.startError.value).toBe(DEFAULT_START_ERROR)
  })

  it('重复点击：starting 为 true 时直接返回 false，不重复请求', async () => {
    let resolve: (value: unknown) => void = () => {}
    startProc.mockImplementationOnce(() => new Promise((r) => (resolve = r)))
    const s = useTaskStart()
    const first = s.start({ procDefKey: 'PROC_DEMO', busKey: 'BX', variables: {} })
    expect(s.starting.value).toBe(true)

    const second = await s.start({ procDefKey: 'PROC_DEMO', busKey: 'BX', variables: {} })
    expect(second).toBe(false)
    expect(startProc).toHaveBeenCalledTimes(1)

    resolve(ok({}))
    expect(await first).toBe(true)
    expect(s.starting.value).toBe(false)
  })

  it('reset 清空启动错误与状态', async () => {
    const s = useTaskStart()
    startProc.mockResolvedValueOnce(fail('失败原因'))
    await s.start({ procDefKey: 'PROC_DEMO', busKey: 'BX', variables: {} })
    expect(s.startError.value).toBe('失败原因')

    s.reset()
    expect(s.startError.value).toBeNull()
    expect(s.starting.value).toBe(false)
  })
})
