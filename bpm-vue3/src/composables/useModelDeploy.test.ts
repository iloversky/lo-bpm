import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

vi.mock('@/api/legacy', () => ({
  LEGACY_DEPLOY_SUCCESS: '部署成功！',
  LEGACY_SUCCESS: 'success',
  deployModels: vi.fn(),
  joinModelIdAndName: vi.fn()
}))

import { LEGACY_DEPLOY_SUCCESS, deployModels, joinModelIdAndName } from '@/api/legacy'
import { DEPLOYED_DEPLOY_ERROR, DEPLOY_EMPTY_ERROR, useModelDeploy } from './useModelDeploy'

const mockedDeploy = vi.mocked(deployModels)
const mockedJoin = vi.mocked(joinModelIdAndName)

function makeRow(overrides: Partial<ModelItem> = {}): ModelItem {
  return {
    modelId: 41,
    systemId: 4,
    systemName: '演示',
    modelName: '报销流程',
    creUserName: 'ADMIN',
    creTime: '2026-12-15 10:00:00',
    depStatus: '0',
    instCount: '0',
    instId: null,
    defId: null,
    ...overrides
  }
}

describe('useModelDeploy', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedJoin.mockImplementation((id, name) => `${id}:${name}`)
    mockedDeploy.mockResolvedValue(LEGACY_DEPLOY_SUCCESS)
  })

  it('未选中任何流程时抛错且不调部署接口', async () => {
    const s = useModelDeploy()

    await expect(s.deploy([])).rejects.toThrow(DEPLOY_EMPTY_ERROR)

    expect(mockedDeploy).not.toHaveBeenCalled()
  })

  it('选中行含已部署流程时本地拦截，不调部署接口', async () => {
    const s = useModelDeploy()
    const rows = [makeRow(), makeRow({ modelId: 42, modelName: '请假流程', depStatus: '1' })]

    await expect(s.deploy(rows)).rejects.toThrow(DEPLOYED_DEPLOY_ERROR)

    expect(mockedDeploy).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })

  it('多条未部署流程按 id:name 逗号拼接后批量部署', async () => {
    const s = useModelDeploy()
    const rows = [
      makeRow({ modelId: 41, modelName: '报销流程' }),
      makeRow({ modelId: 42, modelName: '请假流程' })
    ]

    const result = await s.deploy(rows)

    expect(mockedJoin).toHaveBeenCalledWith(41, '报销流程')
    expect(mockedJoin).toHaveBeenCalledWith(42, '请假流程')
    expect(mockedDeploy).toHaveBeenCalledWith('41:报销流程,42:请假流程')
    expect(result).toBe('部署成功！')
    expect(s.submitting.value).toBe(false)
  })

  it('后端返回中文错误时原样抛出', async () => {
    mockedDeploy.mockResolvedValueOnce('流程定义xml有错：根节点缺失')
    const s = useModelDeploy()

    await expect(s.deploy([makeRow()])).rejects.toThrow('流程定义xml有错：根节点缺失')

    expect(s.submitting.value).toBe(false)
  })

  it('后端返回空串时用兜底文案，不静默成功', async () => {
    mockedDeploy.mockResolvedValueOnce('')
    const s = useModelDeploy()

    await expect(s.deploy([makeRow()])).rejects.toThrow('部署失败')
  })

  it('请求层抛错时向上抛出并复位 submitting', async () => {
    mockedDeploy.mockRejectedValueOnce(new Error('网络异常'))
    const s = useModelDeploy()

    await expect(s.deploy([makeRow()])).rejects.toThrow('网络异常')

    expect(s.submitting.value).toBe(false)
  })
})
