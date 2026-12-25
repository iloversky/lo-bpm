import { get } from '@/utils/request'
import type { PageResult, ProcInstDetail, ProcInstItem, ProcInstListParams } from './types'

/** 流程实例列表接口路径（T-06 新增后端 GET /api/proc-insts） */
export const PROC_INSTS_ENDPOINT = '/api/proc-insts'

/** 流程实例详情接口路径（统一 REST GET /api/v1/flow/process-instances/{procInstId}） */
export const PROC_INST_INFO_ENDPOINT = '/api/v1/flow/process-instances'

/**
 * 分页查询流程实例列表（T-24）。
 *
 * <p>走 T-07 请求层：自动携带 Session Cookie、注入 AJAX 头、会话过期跳登录，
 * 返回后端 Result 解包后的 PageResult。</p>
 *
 * @param params 筛选与分页参数（字段直接映射后端 ProcInstListQuery）
 * @returns 流程实例分页结果
 */
export function listProcInsts(params: ProcInstListParams = {}): Promise<PageResult<ProcInstItem>> {
  return get<PageResult<ProcInstItem>>(PROC_INSTS_ENDPOINT, params)
}

/**
 * 查询流程实例详情（GET /api/v1/flow/process-instances/{procInstId}）。
 *
 * <p>请求层自动解包统一 Result，成功时返回 data、失败抛出 ApiError（含后端 message）。</p>
 *
 * @param procInstId 流程实例号
 * @returns 流程实例详情
 */
export function getProcInstInfo(procInstId: string): Promise<ProcInstDetail> {
  return get<ProcInstDetail>(`${PROC_INST_INFO_ENDPOINT}/${encodeURIComponent(procInstId)}`)
}
