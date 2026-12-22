import { post, requestRaw } from '@/utils/request'

/**
 * 存量 `/procOperate/**` 接口适配层（T-12 起）。
 *
 * <p>这批接口属后端原有逻辑，参数通过表单字段读取（request.getParameter / 普通方法参数），
 * 因此必须按 application/x-www-form-urlencoded 提交，不能发 JSON。返回多为纯文本
 * （'success' 或中文错误串）而非 JSON Result；create/copyProc 成功时 302 到
 * `/designer?mode=edit&modelId=xxx`，copyProc 失败时 forward 到旧列表页并在隐藏域 resMsg 中带错误文案。
 * 本层把"表单编码 + 文本判定 + 重定向解析 + 错误 HTML 解析 + 冒号参数拼接"集中在此，
 * 业务组件只面对语义化函数。所有请求仍走 T-07 请求层（Cookie/头/会话过期/错误提示一致）。</p>
 */

/** 存量接口路径常量（避免散落魔法字符串） */
export const LEGACY_ENDPOINTS = {
  CHECK_DUP_NAME: '/procOperate/checkDupProcName',
  CREATE: '/procOperate/create',
  COPY_PROC: '/procOperate/copyProc',
  DELETE_MODEL: '/procOperate/deleteModel',
  CHECK_MODEL_STAT: '/procOperate/checkModelStat',
  DEPLOY_MODELS: '/procOperate/deployModels',
  OFFLINE_MODEL: '/procOperate/offlineModel',
  IMPORT_MODEL: '/procOperate/importModel',
  EXPORT_MODEL: '/procOperate/exportModel'
} as const

/** 后端文本接口表示成功的固定值 */
export const LEGACY_SUCCESS = 'success'

/** deleteModel 成功时返回的固定文案（后端 @ResponseBody 直出，不是 'success'） */
export const LEGACY_DELETE_SUCCESS = '删除成功！'

/** deployModels 成功时返回的固定文案（后端 @ResponseBody 直出，不是 'success'） */
export const LEGACY_DEPLOY_SUCCESS = '部署成功！'

/** offlineModel 成功时返回的固定文案（后端 @ResponseBody 直出，不是 'success'） */
export const LEGACY_OFFLINE_SUCCESS = '下线成功！'

/** importModel 成功时写入 resMsg 的固定文案（后端 forward 到旧列表页，不是 'success'） */
export const LEGACY_IMPORT_SUCCESS = '导入成功！'

/** 导入文件大小上限（10MB，前端预校验；后端未限制，属体验性约束） */
export const IMPORT_MAX_FILE_SIZE = 10 * 1024 * 1024

/** 导出响应体为空时的兜底文案（后端 exportModel 异常时返回 null，响应体长度为 0） */
export const EXPORT_EMPTY_ERROR = '导出失败，未获取到流程定义文件'

/** 存量接口统一使用表单编码；后端按 request.getParameter / 方法参数取值的必要条件 */
const LEGACY_FORM_HEADERS = {
  'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8'
} as const

type LegacyFormValue = string | number | boolean
type LegacyFormData = Record<string, LegacyFormValue>

/** 把语义化参数转成后端可识别的表单字段（布尔统一为 'true'/'false'） */
function toLegacyForm(data: LegacyFormData): URLSearchParams {
  const params = new URLSearchParams()
  Object.entries(data).forEach(([key, value]) => {
    params.append(key, String(value))
  })
  return params
}

/** 以 form-urlencoded 调用存量文本接口 */
function postLegacyForm<T>(url: string, data: LegacyFormData): Promise<T> {
  return post<T>(url, toLegacyForm(data), { headers: LEGACY_FORM_HEADERS })
}

/** HTML 实体解码（只覆盖旧页面错误文案常见实体） */
function decodeHtmlEntities(text: string): string {
  const entities: Record<string, string> = {
    amp: '&',
    lt: '<',
    gt: '>',
    quot: '"',
    apos: "'",
    '#39': "'",
    '#x27': "'"
  }
  return text.replace(/&(#x27|#39|amp|lt|gt|quot|apos);/gi, (match, name: string) => {
    return entities[name.toLowerCase()] ?? match
  })
}

/**
 * 从 copyProc 错误分支 forward 回来的旧页面 HTML 中提取 resMsg 隐藏域文案。
 *
 * <p>后端用 `forward:/procOperate/findAllModel?resMsg=...`，属于服务端内部转发，
 * 浏览器/axios 的 responseURL 仍是 /procOperate/copyProc，无法从 URL 取错；
 * 旧页面把 resMsg 渲染到 `<input id="resMsg" value="...">`，故在此解析。</p>
 */
export function parseResMsgFromHtml(html: unknown): string | null {
  if (typeof html !== 'string') return null
  const inputMatch = html.match(/<input\b[^>]*\bid=["']resMsg["'][^>]*>/i)
  if (!inputMatch) return null
  const valueMatch = inputMatch[0].match(/\bvalue=["']([^"']*)["']/i)
  const message = valueMatch ? decodeHtmlEntities(valueMatch[1]).trim() : ''
  return message || null
}

/**
 * 把 modelId 与 modelName 拼成后端约定参数 `id:name`（AC-02.3，前端统一封装）。
 */
export function joinModelIdAndName(modelId: string | number, modelName: string): string {
  return `${modelId}:${modelName}`
}

/**
 * 从 modelIdAndName 中取出 modelId（第一段，兼容 id 含特殊字符时只取冒号前）。
 */
export function extractModelId(modelIdAndName: string): string {
  const index = modelIdAndName.indexOf(':')
  return index === -1 ? modelIdAndName : modelIdAndName.slice(0, index)
}

/**
 * 从最终响应 URL 中解析 modelId 查询参数。
 *
 * <p>后端 create 成功后返回 302 到 `/designer?mode=edit&modelId=xxx`，浏览器/XHR 跟随后可读取
 * responseURL；解析失败返回 null，由调用方决定如何提示（避免静默吞掉）。</p>
 */
export function parseModelIdFromUrl(responseUrl: string): string | null {
  try {
    // 兼容相对 URL：以当前源为基准补全
    const url = new URL(responseUrl, window.location.origin)
    return url.searchParams.get('modelId')
  } catch {
    return null
  }
}

/**
 * 检查流程名称是否重复。
 *
 * @returns 后端返回的文本：'success' 表示可用，其余为可直接展示的中文错误
 */
export function checkDupProcName(modelName: string, systemId: string): Promise<string> {
  return postLegacyForm<string>(LEGACY_ENDPOINTS.CHECK_DUP_NAME, { modelName, systemId })
}

/**
 * 检查流程状态（如是否已部署不可删改）。
 *
 * @returns 'success' 表示校验通过，其余为可直接展示的中文错误
 */
export function checkModelStat(
  modelIdAndName: string,
  ifDelete: boolean,
  ifDeployed: boolean
): Promise<string> {
  return postLegacyForm<string>(LEGACY_ENDPOINTS.CHECK_MODEL_STAT, {
    modelIdAndName,
    ifDelete,
    ifDeployed
  })
}

/**
 * 删除流程定义。
 *
 * <p>后端 `deleteModel` 是 @ResponseBody 文本接口：成功返回固定文案
 * `删除成功！`，业务失败返回中文错误串（如“流程已被部署，不能删除！”）。
 * 这里只做请求与文本透传，判定由业务 composable 处理。</p>
 *
 * @returns 后端返回的文本（成功文案或可直接展示的中文错误）
 */
export function deleteModel(modelIdAndName: string): Promise<string> {
  return postLegacyForm<string>(LEGACY_ENDPOINTS.DELETE_MODEL, { modelIdAndName })
}

/**
 * 新增流程定义。
 *
 * <p>后端成功时 302 到 /designer?mode=edit&modelId=xxx；用原始响应通道读取最终 URL 并解析 modelId。
 * 解析失败抛 Error（由调用方组件处理），不走请求层的统一提示以免重复。</p>
 *
 * @returns 新建模型的 modelId
 */
export async function createModel(
  systemId: string,
  modalName: string,
  modalDesc: string
): Promise<string> {
  const response = await requestRaw({
    method: 'POST',
    url: LEGACY_ENDPOINTS.CREATE,
    data: toLegacyForm({ systemId, modalName, modalDesc }),
    headers: LEGACY_FORM_HEADERS
  })
  const responseUrl = response.request?.responseURL
  const modelId = typeof responseUrl === 'string' ? parseModelIdFromUrl(responseUrl) : null
  if (!modelId) {
    throw new Error('新增流程成功，但未能从响应中解析出模型 ID')
  }
  return modelId
}

/**
 * 复制新增流程定义（T-13）。
 *
 * <p>参数 `oriModelIdAndName` 由调用方用 joinModelIdAndName 生成（AC-02.3）。
 * 成功：302 到 /designer?mode=edit&modelId=xxx，解析新 modelId；
 * 失败：服务端 forward 到旧列表页，错误文案在 HTML 的 #resMsg 隐藏域，解析后原样抛出。</p>
 *
 * @returns 复制生成的新模型 modelId
 */
export async function copyModel(
  oriModelIdAndName: string,
  systemId: string,
  modelName: string,
  modelDesc: string
): Promise<string> {
  const response = await requestRaw({
    method: 'POST',
    url: LEGACY_ENDPOINTS.COPY_PROC,
    data: toLegacyForm({ oriModelIdAndName, systemId, modelName, modelDesc }),
    headers: LEGACY_FORM_HEADERS
  })
  const responseUrl = response.request?.responseURL
  const modelId = typeof responseUrl === 'string' ? parseModelIdFromUrl(responseUrl) : null
  if (modelId) return modelId

  const resMsg = parseResMsgFromHtml(response.data)
  throw new Error(resMsg || '复制流程失败，未能从响应中解析出模型 ID')
}

/**
 * 批量部署流程定义（T-16）。
 *
 * <p>后端 `deployModels(String modelIds)` 接收以英文逗号分隔的 `id:name` 串，
 * 逐个部署；成功返回固定文本“部署成功！”，失败返回中文错误串
 * （“流程定义xml有错：...”或 BusinessException 文案）。参数拼接由调用方
 * 用 joinModelIdAndName + join(',') 生成，本层只负责表单编码提交与文本透传。</p>
 *
 * @param modelIds 逗号分隔的 `id:name` 串
 * @returns 后端返回的文本（成功文案或可直接展示的中文错误）
 */
export function deployModels(modelIds: string): Promise<string> {
  return postLegacyForm<string>(LEGACY_ENDPOINTS.DEPLOY_MODELS, { modelIds })
}

/**
 * 下线流程定义（T-17）。
 *
 * <p>后端 `offlineModel(String modelIdAndName)` 是 @ResponseBody 文本接口：
 * 成功返回固定文本“下线成功！”，业务失败返回中文串（如“该流程有正在运行中的实例，
 * 无法下线！”、“该流程已在下线状态，请刷新浏览器！”）。真正的状态约束在后端
 * `offlineModelById` 中（findTaskByModelId > 0 拒绝），前端只做友好前置提示。</p>
 *
 * @param modelIdAndName 由 joinModelIdAndName 生成的 `id:name` 串
 * @returns 后端返回的文本（成功文案或可直接展示的中文错误）
 */
export function offlineModel(modelIdAndName: string): Promise<string> {
  return postLegacyForm<string>(LEGACY_ENDPOINTS.OFFLINE_MODEL, { modelIdAndName })
}

/**
 * 导入流程定义（T-18）。
 *
 * <p>后端 `importModel(@RequestParam("file") MultipartFile file, String systemId, HttpSession)`
 * 接收 multipart/form-data：字段 `file` + `systemId`。不手动设置 Content-Type，
 * 由浏览器/axios 生成带 boundary 的 multipart 头。成功/失败都通过服务端 forward 到
 * 旧列表页 `findAllModel?resMsg=...`，结果文案在 HTML 的 #resMsg 隐藏域，故用
 * rawResponse 通道读取响应体并复用 parseResMsgFromHtml 解析。</p>
 *
 * @param file 已通过前端预校验的 .bpmn / .bpmn20.xml 文件
 * @param systemId 系统别 id
 * @returns 后端 resMsg（成功文案或可直接展示的中文错误）
 */
export async function importModel(file: File, systemId: string): Promise<string> {
  const formData = new FormData()
  formData.append('file', file, file.name)
  formData.append('systemId', systemId)

  const response = await requestRaw({
    method: 'POST',
    url: LEGACY_ENDPOINTS.IMPORT_MODEL,
    data: formData
  })
  const resMsg = parseResMsgFromHtml(response.data)
  if (!resMsg) {
    throw new Error('导入失败，未能从响应中解析结果')
  }
  return resMsg
}

/** 导出结果：流程定义文件与下载文件名 */
export interface ExportedModelFile {
  blob: Blob
  filename: string
}

/** 读取响应头（兼容 axios AxiosHeaders 的 get 与普通对象） */
function readResponseHeader(response: { headers?: unknown }, name: string): string | null {
  const headers = response.headers as
    | { get?: (key: string) => unknown; [key: string]: unknown }
    | undefined
  if (!headers) return null
  if (typeof headers.get === 'function') {
    const value = headers.get(name)
    return typeof value === 'string' ? value : null
  }
  const value = headers[name.toLowerCase()] ?? headers[name]
  return typeof value === 'string' ? value : null
}

/** 去掉路径部分与首尾空白，避免响应头中的文件名携带目录 */
function sanitizeFileName(name: string): string | null {
  const trimmed = name.trim()
  if (!trimmed) return null
  const base = trimmed.split(/[\\/]/).pop()?.trim() ?? ''
  return base || null
}

/**
 * 解码后端 GBK 响应头文本。
 *
 * <p>后端 exportModel 用 `new String(fileName.getBytes("gbk"), "iso8859-1")` 写
 * Content-Disposition，浏览器/axios 读到的字符串是“每个 GBK 字节映射成 latin1 字符”。
 * 这里把字符码还原为字节后按 GBK 解码；已是正常文本（含 >0xff 字符）时原样返回。</p>
 */
function decodeLegacyHeaderText(raw: string): string {
  const codes: number[] = []
  for (let i = 0; i < raw.length; i++) {
    const code = raw.charCodeAt(i)
    if (code > 0xff) return raw
    codes.push(code)
  }
  if (typeof TextDecoder === 'undefined') return raw
  try {
    return new TextDecoder('gbk').decode(new Uint8Array(codes))
  } catch {
    return raw
  }
}

/**
 * 从 Content-Disposition 响应头解析导出文件名（T-19）。
 *
 * <p>优先支持 RFC 5987 的 `filename*=UTF-8''...`；否则读取 `filename=` 并按
 * 后端 GBK→ISO-8859-1 的写法解码。解析不出或为空时返回 null，由调用方回退。</p>
 */
export function parseExportFilename(contentDisposition: string | null): string | null {
  if (!contentDisposition) return null

  const starMatch = contentDisposition.match(/filename\*\s*=\s*([^;]+)/i)
  if (starMatch) {
    let value = starMatch[1].trim().replace(/^["']|["']$/g, '')
    const charsetIndex = value.indexOf("''")
    if (charsetIndex >= 0) value = value.slice(charsetIndex + 2)
    try {
      const name = sanitizeFileName(decodeURIComponent(value))
      if (name) return name
    } catch {
      // 非法百分号编码时回退到 filename 分支
    }
  }

  const plainMatch = contentDisposition.match(/filename\s*=\s*(?:"([^"]*)"|([^;]+))/i)
  if (!plainMatch) return null
  const raw = (plainMatch[1] ?? plainMatch[2] ?? '').trim()
  if (!raw) return null
  return sanitizeFileName(decodeLegacyHeaderText(raw))
}

/**
 * 导出流程定义 `.bpmn` 文件（T-19）。
 *
 * <p>后端 `@RequestMapping("/exportModel")` 接收 GET 参数 `modelIdAndName`，返回
 * `ResponseEntity<byte[]>`，Content-Type 为 application/octet-stream，
 * Content-Disposition 中 `filename` 按 GBK→ISO-8859-1 写入中文流程名。这里用
 * rawResponse 通道以 blob 读取响应体，确保不把二进制当文本解包；响应体为空
 * （后端 exportModel 捕获异常后返回 null）时抛兜底错误，不静默生成空文件。</p>
 *
 * @param modelIdAndName 由 joinModelIdAndName 生成的 `id:name` 串
 * @param fallbackModelName 响应头无有效文件名时的回退流程名
 */
export async function exportModel(
  modelIdAndName: string,
  fallbackModelName: string
): Promise<ExportedModelFile> {
  const response = await requestRaw({
    method: 'GET',
    url: LEGACY_ENDPOINTS.EXPORT_MODEL,
    params: { modelIdAndName },
    responseType: 'blob'
  })
  const data: unknown = response.data
  const blob = data instanceof Blob ? data : null
  if (!blob || blob.size === 0) {
    throw new Error(EXPORT_EMPTY_ERROR)
  }
  const filename =
    parseExportFilename(readResponseHeader(response, 'content-disposition')) ||
    `${fallbackModelName.trim() || 'process'}.bpmn`
  return { blob, filename }
}
