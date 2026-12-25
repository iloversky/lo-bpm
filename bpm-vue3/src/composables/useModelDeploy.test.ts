import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

vi.mock('@/api/designer', () => ({ deployDesignerModel: vi.fn() }))

import { deployDesignerModel } from '@/api/designer'
import { DEPLOYED_DEPLOY_ERROR, DEPLOY_EMPTY_ERROR, useModelDeploy } from './useModelDeploy'

const mockedDeploy = vi.mocked(deployDesignerModel)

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

function makeDeployResult() {
  return {
    deploymentId: 'dep-1',
    processDefinitionId: 'def-1',
    processDefinitionKey: 'process_41',
    version: 1
  }
}

describe('useModelDeploy', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    mockedDeploy.mockResolvedValue(makeDeployResult())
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

  it('多条未部署流程逐条部署', async () => {
    const s = useModelDeploy()
    const rows = [
      makeRow({ modelId: 41, modelName: '报销流程' }),
      makeRow({ modelId: 42, modelName: '请假流程' })
    ]

    const result = await s.deploy(rows)

    expect(mockedDeploy).toHaveBeenCalledTimes(2)
    expect(mockedDeploy).toHaveBeenNthCalledWith(1, 41)
    expect(mockedDeploy).toHaveBeenNthCalledWith(2, 42)
    expect(result).toBe('部署成功！')
    expect(s.submitting.value).toBe(false)
  })

  it('某条部署失败时中断并带上流程名', async () => {
    mockedDeploy
      .mockResolvedValueOnce(makeDeployResult())
      .mockRejectedValueOnce(new Error('流程定义xml有错：根节点缺失'))
    const s = useModelDeploy()
    const rows = [
      makeRow({ modelId: 41, modelName: '报销流程' }),
      makeRow({ modelId: 42, modelName: '请假流程' })
    ]

    await expect(s.deploy(rows)).rejects.toThrow('「请假流程」部署失败：流程定义xml有错：根节点缺失')

    expect(mockedDeploy).toHaveBeenCalledTimes(2)
    expect(s.submitting.value).toBe(false)
  })
})