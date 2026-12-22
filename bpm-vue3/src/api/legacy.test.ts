import { beforeEach, describe, expect, it, vi } from 'vitest'

// mock 请求层，仅验证 legacy.ts 的适配逻辑
vi.mock('@/utils/request', () => ({
  get: vi.fn(),
  post: vi.fn(),
  requestRaw: vi.fn()
}))

import { post, requestRaw } from '@/utils/request'
import {
  EXPORT_EMPTY_ERROR,
  LEGACY_DELETE_SUCCESS,
  LEGACY_DEPLOY_SUCCESS,
  LEGACY_ENDPOINTS,
  LEGACY_IMPORT_SUCCESS,
  LEGACY_OFFLINE_SUCCESS,
  LEGACY_SUCCESS,
  checkDupProcName,
  checkModelStat,
  copyModel,
  createModel,
  deleteModel,
  deployModels,
  exportModel,
  extractModelId,
  importModel,
  offlineModel,
  joinModelIdAndName,
  parseExportFilename,
  parseModelIdFromUrl,
  parseResMsgFromHtml
} from './legacy'

const mockedPost = vi.mocked(post)
const mockedRequestRaw = vi.mocked(requestRaw)

const LEGACY_FORM_CONTENT_TYPE = 'application/x-www-form-urlencoded;charset=UTF-8'

/** 取调用参数中的表单体，顺带断言存量接口确实用 form-urlencoded */
function legacyFormData(data: unknown): URLSearchParams {
  expect(data).toBeInstanceOf(URLSearchParams)
  return data as URLSearchParams
}

describe('legacy 参数拼接纯函数', () => {
  it('joinModelIdAndName 生成 id:name 格式', () => {
    expect(joinModelIdAndName('41', '报销流程')).toBe('41:报销流程')
    expect(joinModelIdAndName(7, '请假')).toBe('7:请假')
  })

  it('extractModelId 取冒号前第一段，无冒号时原样返回', () => {
    expect(extractModelId('41:报销流程')).toBe('41')
    expect(extractModelId('7')).toBe('7')
    expect(extractModelId('41:a:b')).toBe('41')
  })

  it('parseModelIdFromUrl 从绝对/相对 URL 解析 modelId', () => {
    expect(parseModelIdFromUrl('http://localhost:5173/modeler?modelId=41')).toBe('41')
    expect(parseModelIdFromUrl('/modeler;jsessionid=abc?modelId=99')).toBe('99')
  })

  it('parseModelIdFromUrl 无 modelId 或非法 URL 时返回 null', () => {
    expect(parseModelIdFromUrl('/modeler')).toBeNull()
    expect(parseModelIdFromUrl('http://[invalid')).toBeNull()
  })
})

describe('legacy 文本接口', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('checkDupProcName 以表单编码 POST 并透传文本结果', async () => {
    mockedPost.mockResolvedValueOnce(LEGACY_SUCCESS)

    const result = await checkDupProcName('报销流程', '4')

    const [url, data, config] = mockedPost.mock.calls[0]
    expect(url).toBe(LEGACY_ENDPOINTS.CHECK_DUP_NAME)
    expect(legacyFormData(data).get('modelName')).toBe('报销流程')
    expect(legacyFormData(data).get('systemId')).toBe('4')
    expect(config?.headers).toEqual({ 'Content-Type': LEGACY_FORM_CONTENT_TYPE })
    expect(result).toBe('success')
  })

  it('checkDupProcName 返回错误文案时原样透传', async () => {
    mockedPost.mockResolvedValueOnce('流程名称重复，操作失败！')
    await expect(checkDupProcName('x', '4')).resolves.toBe('流程名称重复，操作失败！')
  })

  it('checkModelStat 以表单编码传 ifDelete/ifDeployed 布尔参数', async () => {
    mockedPost.mockResolvedValueOnce(LEGACY_SUCCESS)

    await checkModelStat('41:报销流程', true, false)

    const [url, data, config] = mockedPost.mock.calls[0]
    expect(url).toBe(LEGACY_ENDPOINTS.CHECK_MODEL_STAT)
    const form = legacyFormData(data)
    expect(form.get('modelIdAndName')).toBe('41:报销流程')
    expect(form.get('ifDelete')).toBe('true')
    expect(form.get('ifDeployed')).toBe('false')
    expect(config?.headers).toEqual({ 'Content-Type': LEGACY_FORM_CONTENT_TYPE })
  })
})

describe('createModel', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('以表单编码 POST create 并从重定向 responseURL 解析 modelId', async () => {
    mockedRequestRaw.mockResolvedValueOnce({
      request: { responseURL: 'http://localhost:5173/modeler?modelId=41' }
    } as never)

    const modelId = await createModel('4', '报销流程', '描述')

    const [config] = mockedRequestRaw.mock.calls[0]
    expect(config.method).toBe('POST')
    expect(config.url).toBe(LEGACY_ENDPOINTS.CREATE)
    const form = legacyFormData(config.data)
    expect(form.get('systemId')).toBe('4')
    expect(form.get('modalName')).toBe('报销流程')
    expect(form.get('modalDesc')).toBe('描述')
    expect(config.headers).toEqual({ 'Content-Type': LEGACY_FORM_CONTENT_TYPE })
    expect(modelId).toBe('41')
  })

  it('响应 URL 无 modelId 时抛错，不静默吞掉', async () => {
    mockedRequestRaw.mockResolvedValueOnce({
      request: { responseURL: 'http://localhost:5173/modeler' }
    } as never)

    await expect(createModel('4', 'x', '')).rejects.toThrow('未能从响应中解析出模型 ID')
  })

  it('请求层抛错时向上抛出，由组件处理', async () => {
    mockedRequestRaw.mockRejectedValueOnce(new Error('网络异常'))

    await expect(createModel('4', 'x', '')).rejects.toThrow('网络异常')
  })
})

describe('parseResMsgFromHtml', () => {
  it('从旧页面隐藏域提取 resMsg 并解码常见实体', () => {
    const html = '<input type="hidden" id="resMsg" value="流程名称重复&amp;操作失败！"/>'
    expect(parseResMsgFromHtml(html)).toBe('流程名称重复&操作失败！')
  })

  it('无隐藏域或非字符串输入时返回 null', () => {
    expect(parseResMsgFromHtml('<div>ok</div>')).toBeNull()
    expect(parseResMsgFromHtml(123)).toBeNull()
  })
})

describe('copyModel', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('以表单编码 POST copyProc 并从重定向解析新 modelId', async () => {
    mockedRequestRaw.mockResolvedValueOnce({
      request: { responseURL: 'http://localhost:5173/modeler?modelId=99' }
    } as never)

    const modelId = await copyModel('41:报销流程', '4', '报销流程_copy', '副本')

    const [config] = mockedRequestRaw.mock.calls[0]
    expect(config.method).toBe('POST')
    expect(config.url).toBe(LEGACY_ENDPOINTS.COPY_PROC)
    const form = legacyFormData(config.data)
    expect(form.get('oriModelIdAndName')).toBe('41:报销流程')
    expect(form.get('systemId')).toBe('4')
    expect(form.get('modelName')).toBe('报销流程_copy')
    expect(form.get('modelDesc')).toBe('副本')
    expect(config.headers).toEqual({ 'Content-Type': LEGACY_FORM_CONTENT_TYPE })
    expect(modelId).toBe('99')
  })

  it('失败分支解析旧页面 resMsg 并原样抛出', async () => {
    mockedRequestRaw.mockResolvedValueOnce({
      data: '<input type="hidden" id="resMsg" value="流程名称重复，操作失败！"/>',
      request: { responseURL: 'http://localhost:5173/procOperate/copyProc' }
    } as never)

    await expect(copyModel('41:x', '4', 'x_copy', '')).rejects.toThrow('流程名称重复，操作失败！')
  })

  it('无 modelId 且无 resMsg 时抛兜底文案，不静默成功', async () => {
    mockedRequestRaw.mockResolvedValueOnce({ data: '<html></html>' } as never)

    await expect(copyModel('41:x', '4', 'x_copy', '')).rejects.toThrow('复制流程失败')
  })

  it('请求层抛错时向上抛出', async () => {
    mockedRequestRaw.mockRejectedValueOnce(new Error('网络异常'))

    await expect(copyModel('41:x', '4', 'x_copy', '')).rejects.toThrow('网络异常')
  })
})

describe('deleteModel', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('以表单编码 POST deleteModel 并透传成功文案', async () => {
    mockedPost.mockResolvedValueOnce(LEGACY_DELETE_SUCCESS)

    const result = await deleteModel('41:报销流程')

    const [url, data, config] = mockedPost.mock.calls[0]
    expect(url).toBe(LEGACY_ENDPOINTS.DELETE_MODEL)
    expect(legacyFormData(data).get('modelIdAndName')).toBe('41:报销流程')
    expect(config?.headers).toEqual({ 'Content-Type': LEGACY_FORM_CONTENT_TYPE })
    expect(result).toBe('删除成功！')
  })

  it('业务失败时中文文案原样透传，不改写为成功', async () => {
    mockedPost.mockResolvedValueOnce('流程已被部署，不能删除！')

    await expect(deleteModel('41:x')).resolves.toBe('流程已被部署，不能删除！')
  })
})

describe('deployModels', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('以表单编码 POST deployModels，逗号拼接的 id:name 串原样透传', async () => {
    mockedPost.mockResolvedValueOnce(LEGACY_DEPLOY_SUCCESS)

    const result = await deployModels('41:报销流程,42:请假流程')

    const [url, data, config] = mockedPost.mock.calls[0]
    expect(url).toBe(LEGACY_ENDPOINTS.DEPLOY_MODELS)
    expect(legacyFormData(data).get('modelIds')).toBe('41:报销流程,42:请假流程')
    expect(config?.headers).toEqual({ 'Content-Type': LEGACY_FORM_CONTENT_TYPE })
    expect(result).toBe('部署成功！')
  })

  it('业务失败时中文错误原样透传，不改写为成功', async () => {
    mockedPost.mockResolvedValueOnce('流程定义xml有错：根节点缺失')

    await expect(deployModels('41:x')).resolves.toBe('流程定义xml有错：根节点缺失')
  })
})

describe('offlineModel', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('以表单编码 POST offlineModel 并透传成功文案', async () => {
    mockedPost.mockResolvedValueOnce(LEGACY_OFFLINE_SUCCESS)

    const result = await offlineModel('41:报销流程')

    const [url, data, config] = mockedPost.mock.calls[0]
    expect(url).toBe(LEGACY_ENDPOINTS.OFFLINE_MODEL)
    expect(legacyFormData(data).get('modelIdAndName')).toBe('41:报销流程')
    expect(config?.headers).toEqual({ 'Content-Type': LEGACY_FORM_CONTENT_TYPE })
    expect(result).toBe('下线成功！')
  })

  it('业务失败时中文错误原样透传，不改写为成功', async () => {
    mockedPost.mockResolvedValueOnce('该流程有正在运行中的实例，无法下线！')

    await expect(offlineModel('41:x')).resolves.toBe('该流程有正在运行中的实例，无法下线！')
  })
})

describe('importModel', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('以 multipart FormData POST importModel 并从 resMsg 隐藏域解析成功文案', async () => {
    mockedRequestRaw.mockResolvedValueOnce({
      data: '<input type="hidden" id="resMsg" value="导入成功！"/>'
    } as never)
    const file = new File(['<definitions/>'], '报销流程.bpmn', { type: 'text/xml' })

    const result = await importModel(file, '4')

    const [config] = mockedRequestRaw.mock.calls[0]
    expect(config.method).toBe('POST')
    expect(config.url).toBe(LEGACY_ENDPOINTS.IMPORT_MODEL)
    expect(config.data).toBeInstanceOf(FormData)
    const form = config.data as FormData
    expect((form.get('file') as File).name).toBe('报销流程.bpmn')
    expect(form.get('systemId')).toBe('4')
    // multipart 的 Content-Type（含 boundary）交给 axios/浏览器生成，不手动设置
    expect(config.headers).toBeUndefined()
    expect(result).toBe(LEGACY_IMPORT_SUCCESS)
  })

  it('后端 forward 的中文错误原样解析返回', async () => {
    mockedRequestRaw.mockResolvedValueOnce({
      data: '<input type="hidden" id="resMsg" value="流程名称重复，操作失败！"/>'
    } as never)

    await expect(importModel(new File(['x'], 'x.bpmn'), '4')).resolves.toBe('流程名称重复，操作失败！')
  })

  it('响应无 resMsg 时抛兜底错误，不静默成功', async () => {
    mockedRequestRaw.mockResolvedValueOnce({ data: '<html></html>' } as never)

    await expect(importModel(new File(['x'], 'x.bpmn'), '4')).rejects.toThrow('未能从响应中解析结果')
  })

  it('请求层抛错时向上抛出', async () => {
    mockedRequestRaw.mockRejectedValueOnce(new Error('网络异常'))

    await expect(importModel(new File(['x'], 'x.bpmn'), '4')).rejects.toThrow('网络异常')
  })
})

describe('parseExportFilename', () => {
  /** 后端按 GBK→ISO-8859-1 写入响应头后，浏览器读到的“测试流程”形态字符串 */
  const gbkMojibake = String.fromCharCode(0xb2, 0xe2, 0xca, 0xd4, 0xc1, 0xf7, 0xb3, 0xcc)

  it('解析普通带引号的 filename', () => {
    expect(parseExportFilename('attachment;filename="demo.bpmn"')).toBe('demo.bpmn')
    expect(parseExportFilename('attachment; filename=demo.bpmn')).toBe('demo.bpmn')
  })

  it('把 GBK→latin1 的中文文件名解码回中文', () => {
    expect(parseExportFilename(`attachment;filename=${gbkMojibake}.bpmn`)).toBe(
      '测试流程.bpmn'
    )
  })

  it('优先解析 RFC 5987 的 filename*（UTF-8 百分号编码）', () => {
    expect(
      parseExportFilename("attachment; filename*=UTF-8''%E6%B5%8B%E8%AF%95.bpmn")
    ).toBe('测试.bpmn')
  })

  it('去掉路径部分，避免响应头携带目录', () => {
    expect(parseExportFilename('attachment;filename="..\\\\evil\\\\a.bpmn"')).toBe('a.bpmn')
  })

  it('缺失、空值或仅路径时返回 null', () => {
    expect(parseExportFilename(null)).toBeNull()
    expect(parseExportFilename('attachment')).toBeNull()
    expect(parseExportFilename('attachment;filename=')).toBeNull()
    expect(parseExportFilename('attachment;filename="////"')).toBeNull()
  })
})

describe('exportModel', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('以 GET blob 请求 exportModel，并从 Content-Disposition 解析 GBK 文件名', async () => {
    const blob = new Blob(['<definitions/>'])
    const gbkName = String.fromCharCode(0xb1, 0xa8, 0xcf, 0xfa, 0xc1, 0xf7, 0xb3, 0xcc) + '.bpmn'
    mockedRequestRaw.mockResolvedValueOnce({
      data: blob,
      headers: {
        get: (name: string) =>
          name.toLowerCase() === 'content-disposition' ? `attachment;filename=${gbkName}` : null
      }
    } as never)

    const result = await exportModel('41:报销流程', '报销流程')

    const [config] = mockedRequestRaw.mock.calls[0]
    expect(config.method).toBe('GET')
    expect(config.url).toBe(LEGACY_ENDPOINTS.EXPORT_MODEL)
    expect(config.params).toEqual({ modelIdAndName: '41:报销流程' })
    expect(config.responseType).toBe('blob')
    expect(result.blob).toBe(blob)
    expect(result.filename).toBe('报销流程.bpmn')
  })

  it('响应头无有效文件名时回退为 流程名.bpmn', async () => {
    mockedRequestRaw.mockResolvedValueOnce({
      data: new Blob(['<definitions/>']),
      headers: {}
    } as never)

    const result = await exportModel('41:报销流程', '报销流程')

    expect(result.filename).toBe('报销流程.bpmn')
  })

  it('响应体为空（后端导出异常返回 null）时抛兜底错误，不静默生成空文件', async () => {
    mockedRequestRaw.mockResolvedValueOnce({
      data: new Blob([]),
      headers: {}
    } as never)

    await expect(exportModel('999:x', '不存在')).rejects.toThrow(EXPORT_EMPTY_ERROR)
  })

  it('请求层抛错时向上抛出', async () => {
    mockedRequestRaw.mockRejectedValueOnce(new Error('网络异常'))

    await expect(exportModel('41:x', 'x')).rejects.toThrow('网络异常')
  })
})
