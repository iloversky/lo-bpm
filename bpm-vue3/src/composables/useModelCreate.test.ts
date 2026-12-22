import { beforeEach, describe, expect, it, vi } from 'vitest'

const push = vi.fn()

vi.mock('vue-router', () => ({
  useRouter: () => ({ push })
}))

vi.mock('@/api/legacy', () => ({
  LEGACY_SUCCESS: 'success',
  checkDupProcName: vi.fn(),
  createModel: vi.fn()
}))

vi.mock('@/api/designer', () => ({
  createDesignerModel: vi.fn()
}))

import { LEGACY_SUCCESS, checkDupProcName, createModel } from '@/api/legacy'
import { createDesignerModel } from '@/api/designer'
import { useModelCreate } from './useModelCreate'

const mockedCheckDup = vi.mocked(checkDupProcName)
const mockedCreate = vi.mocked(createModel)
const mockedCreateV2 = vi.mocked(createDesignerModel)

describe('useModelCreate', () => {
  const onSuccess = vi.fn()

  beforeEach(() => {
    vi.resetAllMocks()
    push.mockResolvedValue(undefined)
    mockedCheckDup.mockResolvedValue(LEGACY_SUCCESS)
    mockedCreate.mockResolvedValue('41')
    mockedCreateV2.mockResolvedValue(77)
  })

  it('open 重置表单并显示弹层，close 隐藏', () => {
    const s = useModelCreate(onSuccess)
    s.form.systemId = '4'
    s.form.modelName = '旧值'
    s.open()
    expect(s.visible.value).toBe(true)
    expect(s.form.systemId).toBe('')
    expect(s.form.modelName).toBe('')
    s.close()
    expect(s.visible.value).toBe(false)
  })

  it('validate 校验必填项', () => {
    const s = useModelCreate(onSuccess)
    s.open()
    expect(s.validate()).toBe('请选择系统别')
    s.form.systemId = '4'
    expect(s.validate()).toBe('请输入流程名称')
    s.form.modelName = '  报销  '
    expect(s.validate()).toBeNull()
  })

  it('本地校验失败时不调用后端接口', async () => {
    const s = useModelCreate(onSuccess)
    s.open()
    await expect(s.submit()).rejects.toThrow('请选择系统别')
    expect(mockedCheckDup).not.toHaveBeenCalled()
    expect(mockedCreate).not.toHaveBeenCalled()
  })

  it('完整流程（默认 v2）：重名校验→createDesignerModel→关弹层→刷新回调→跳新版设计器', async () => {
    const s = useModelCreate(onSuccess)
    s.open()
    s.form.systemId = '4'
    s.form.modelName = '  报销流程  '
    s.form.modelDesc = '  描述  '

    const modelId = await s.submit()

    expect(mockedCheckDup).toHaveBeenCalledWith('报销流程', '4')
    expect(mockedCreateV2).toHaveBeenCalledWith({ name: '报销流程', description: '描述', systemId: 4 })
    expect(mockedCreate).not.toHaveBeenCalled()
    expect(modelId).toBe('77')
    expect(s.visible.value).toBe(false)
    expect(onSuccess).toHaveBeenCalledTimes(1)
    expect(push).toHaveBeenCalledWith({ name: 'designer', query: { mode: 'edit', modelId: '77' } })
    expect(s.submitting.value).toBe(false)
  })

  it('重名校验失败时抛后端文案，不调用 create', async () => {
    mockedCheckDup.mockResolvedValueOnce('流程名称重复，操作失败！')
    const s = useModelCreate(onSuccess)
    s.open()
    s.form.systemId = '4'
    s.form.modelName = '报销流程'

    await expect(s.submit()).rejects.toThrow('流程名称重复，操作失败！')

    expect(mockedCreateV2).not.toHaveBeenCalled()
    expect(mockedCreate).not.toHaveBeenCalled()
    expect(onSuccess).not.toHaveBeenCalled()
    expect(push).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('create 失败时错误上抛，不关弹层不跳转', async () => {
    mockedCreateV2.mockRejectedValueOnce(new Error('网络异常'))
    const s = useModelCreate(onSuccess)
    s.open()
    s.form.systemId = '4'
    s.form.modelName = '报销流程'

    await expect(s.submit()).rejects.toThrow('网络异常')

    expect(s.visible.value).toBe(true)
    expect(onSuccess).not.toHaveBeenCalled()
    expect(push).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })
})

