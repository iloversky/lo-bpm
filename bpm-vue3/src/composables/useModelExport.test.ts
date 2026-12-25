import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { ModelItem } from '@/api/types'

vi.mock('@/api/designer', () => ({ exportDesignerModel: vi.fn() }))

vi.mock('@/utils/download', () => ({
  triggerBlobDownload: vi.fn()
}))

import { exportDesignerModel } from '@/api/designer'
import { triggerBlobDownload } from '@/utils/download'
import { useModelExport } from './useModelExport'

const mockedExport = vi.mocked(exportDesignerModel)
const mockedDownload = vi.mocked(triggerBlobDownload)

function makeRow(overrides: Partial<ModelItem> = {}): ModelItem {
  return {
    modelId: 41,
    systemId: 4,
    systemName: '演示',
    modelName: '报销流程',
    creUserName: 'ADMIN',
    creTime: '2026-12-15 10:00:00',
    depStatus: '1',
    instCount: '0',
    instId: null,
    defId: 'demo:1:1',
    category: 'bpmn2',
    ...overrides
  }
}

describe('useModelExport', () => {
  const blob = new Blob(['<definitions/>'])

  beforeEach(() => {
    vi.resetAllMocks()
    mockedExport.mockResolvedValue({ blob, filename: '报销流程.bpmn20.xml' })
  })

  it('调用新版导出接口并触发下载，返回文件名', async () => {
    const s = useModelExport()

    const filename = await s.exportFlow(makeRow())

    expect(mockedExport).toHaveBeenCalledWith(41, '报销流程')
    expect(mockedDownload).toHaveBeenCalledWith(blob, '报销流程.bpmn20.xml')
    expect(filename).toBe('报销流程.bpmn20.xml')
    expect(s.submitting.value).toBe(false)
  })

  it('导出失败时向上抛出并复位 submitting，不触发下载', async () => {
    mockedExport.mockRejectedValueOnce(new Error('导出失败：流程内容为空'))
    const s = useModelExport()

    await expect(s.exportFlow(makeRow())).rejects.toThrow('导出失败：流程内容为空')

    expect(mockedDownload).not.toHaveBeenCalled()
    expect(s.submitting.value).toBe(false)
  })
})