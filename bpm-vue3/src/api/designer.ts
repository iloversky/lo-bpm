import { del, get, post, put, requestRaw } from '@/utils/request'
import { parseExportFilename } from '@/utils/filename'

/**
 * 新版流程设计器接口封装（三期 D-03）。
 *
 * <p>后端接口统一返回 Result<T>，请求层已解包 data 并统一处理错误提示；
 * 路由与参数契约见 docs/研发内部/三期开发计划.md 与 docs/集成开发/接口文档-分类版.md。</p>
 */

export const DESIGNER_ENDPOINTS = {
  MODELS: '/api/designer/models',
  checkName: '/api/designer/models/check-name',
  modelXml: (id: string | number) => `/api/designer/models/${encodeURIComponent(String(id))}/xml`,
  thumbnail: (id: string | number) => `/api/designer/models/${encodeURIComponent(String(id))}/thumbnail`,
  deployModel: (id: string | number) => `/api/designer/models/${encodeURIComponent(String(id))}/deploy`,
  modelStat: (id: string | number) => `/api/designer/models/${encodeURIComponent(String(id))}/stat`,
  copyModel: (id: string | number) => `/api/designer/models/${encodeURIComponent(String(id))}/copy`,
  offlineModel: (id: string | number) => `/api/designer/models/${encodeURIComponent(String(id))}/offline`,
  deleteModel: (id: string | number) => `/api/designer/models/${encodeURIComponent(String(id))}`,
  trace: (procInstId: string) => `/api/designer/trace/${encodeURIComponent(procInstId)}`,
  importModel: '/api/designer/models/import',
  exportModel: (id: string | number) => `/api/designer/models/${encodeURIComponent(String(id))}/export`,
  DICT: '/api/designer/dict'
} as const

/** 新建模型请求体 */
export interface DesignerCreatePayload {
  name: string
  description?: string
  systemId: number
}

/** 保存模型请求体 */
export interface DesignerSavePayload {
  name: string
  description?: string
  xml: string
  /** 画布导出的 SVG，用于后端 Batik 生成缩略图（可选） */
  svg?: string
}

/** 模型读取结果（GET /api/designer/models/{id}/xml） */
export interface DesignerModelDetail {
  modelId: number
  name: string
  description: string | null
  systemId: number | null
  category: string | null
  deployed: boolean
  xml: string
}

/** 部署结果（POST /api/designer/models/{id}/deploy） */
export interface DesignerDeployResult {
  deploymentId: string
  processDefinitionId: string | null
  processDefinitionKey: string | null
  version: number | null
}

/** 追踪态审批意见 */
export interface DesignerCommentItem {
  id: string
  taskId: string | null
  /** 评论所属节点 id（BPMN activityId，用于气泡定位；流程级评论可能为空） */
  nodeId?: string | null
  userId: string | null
  time: string | null
  message: string | null
  fullMessage: string | null
}

/** 追踪态返回结构（GET /api/designer/trace/{procInstId}） */
export interface DesignerTraceResult {
  procInstId: string
  procDefId: string | null
  procDefKey: string | null
  procDefName: string | null
  modelId: number | null
  xml: string
  comments: DesignerCommentItem[]
  activeNodeIds: string[]
  /** 历史已流转节点（不含顺序流），用于追踪态历史节点着色 */
  historyNodeIds?: string[]
}

/** 下拉选项 */
export interface DesignerOptionItem {
  value: string
  label: string
}

/** 可选用户 */
export interface DesignerUserItem {
  username: string
  realname: string
}

/** 系统别 */
export interface DesignerSystemItem {
  id: string
  sysName: string
  sysCode: string
}

/** 设计器字典（GET /api/designer/dict） */
export interface DesignerDict {
  participantTypes: DesignerOptionItem[]
  ccTypes: DesignerOptionItem[]
  users: DesignerUserItem[]
  roles: DesignerOptionItem[]
  departments: DesignerOptionItem[]
  systems: DesignerSystemItem[]
}

/** 新建新版流程模型，返回新模型 id */
export function createDesignerModel(payload: DesignerCreatePayload): Promise<number> {
  return post<number>(DESIGNER_ENDPOINTS.MODELS, payload)
}

/** 读取新版模型 XML 与元信息 */
export function getDesignerModelXml(id: string | number): Promise<DesignerModelDetail> {
  return get<DesignerModelDetail>(DESIGNER_ENDPOINTS.modelXml(id))
}

/** 保存新版模型 XML（同步名称/描述） */
export function saveDesignerModelXml(
  id: string | number,
  payload: DesignerSavePayload
): Promise<DesignerModelDetail> {
  return put<DesignerModelDetail>(DESIGNER_ENDPOINTS.modelXml(id), payload)
}

/** 部署新版模型 */
export function deployDesignerModel(id: string | number): Promise<DesignerDeployResult> {
  return post<DesignerDeployResult>(DESIGNER_ENDPOINTS.deployModel(id))
}

/** 查询流程实例追踪数据 */
export function getDesignerTrace(procInstId: string): Promise<DesignerTraceResult> {
  return get<DesignerTraceResult>(DESIGNER_ENDPOINTS.trace(procInstId))
}

/** 新版模型缩略图地址（列表 img src 直接用，同源自动携带 Session Cookie） */
export function designerThumbnailUrl(id: string | number): string {
  return DESIGNER_ENDPOINTS.thumbnail(id)
}

/** 查询属性面板字典 */
export function getDesignerDict(): Promise<DesignerDict> {
  return get<DesignerDict>(DESIGNER_ENDPOINTS.DICT)
}
/** 新版导入请求体（Q-01） */
export interface DesignerImportPayload {
  name?: string
  description?: string
  systemId: number
  fileName?: string
  xml: string
}

/** 导入文件大小上限（10MB，前端预校验；后端校验 XML 长度 2MB 字符） */
export const IMPORT_MAX_FILE_SIZE = 10 * 1024 * 1024

/** 导入 BPMN 文件为新版 bpmn2 模型 */
export function importDesignerModel(payload: DesignerImportPayload): Promise<number> {
  return post<number>(DESIGNER_ENDPOINTS.importModel, payload)
}

/** 复制模型请求体（POST /api/designer/models/{id}/copy） */
export interface DesignerCopyPayload {
  name: string
  description?: string
  /** 为空时沿用源模型的系统别 */
  systemId?: number
}

/** 模型可操作状态（GET /api/designer/models/{id}/stat） */
export interface DesignerModelStat {
  modelId: number
  deployed: boolean
  runningTaskCount: number
  editable: boolean
  offlineable: boolean
  deletable: boolean
}

/** 校验流程名称在系统别下是否可用（true 表示可用） */
export function checkDesignerModelName(name: string, systemId: string | number): Promise<boolean> {
  return get<boolean>(DESIGNER_ENDPOINTS.checkName, { name, systemId })
}

/** 复制模型，返回新模型 id */
export function copyDesignerModel(
  sourceModelId: string | number,
  payload: DesignerCopyPayload
): Promise<number> {
  return post<number>(DESIGNER_ENDPOINTS.copyModel(sourceModelId), payload)
}

/** 查询模型可操作状态 */
export function getDesignerModelStat(modelId: string | number): Promise<DesignerModelStat> {
  return get<DesignerModelStat>(DESIGNER_ENDPOINTS.modelStat(modelId))
}

/** 下线模型（删除部署，保留历史实例） */
export function offlineDesignerModel(modelId: string | number): Promise<void> {
  return post<void>(DESIGNER_ENDPOINTS.offlineModel(modelId))
}

/** 删除模型（仅未部署可删） */
export function deleteDesignerModel(modelId: string | number): Promise<void> {
  return del<void>(DESIGNER_ENDPOINTS.deleteModel(modelId))
}

/** 导出新版模型原始 XML（Q-02），返回 blob 与按 Content-Disposition 解析的文件名 */
export async function exportDesignerModel(
  id: string | number,
  fallbackName = ''
): Promise<{ blob: Blob; filename: string }> {
  const response = await requestRaw({
    method: 'GET',
    url: DESIGNER_ENDPOINTS.exportModel(id),
    responseType: 'blob'
  })
  const data: unknown = response.data
  const blob = data instanceof Blob ? data : null
  if (!blob || blob.size === 0) {
    throw new Error('导出失败：流程内容为空')
  }
  const header =
    response.headers && typeof response.headers.get === 'function'
      ? (response.headers.get('content-disposition') as string | null)
      : null
  const filename = parseExportFilename(header) || `${fallbackName.trim() || 'process'}.bpmn20.xml`
  return { blob, filename }
}

