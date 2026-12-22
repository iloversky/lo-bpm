import { get } from '@/utils/request'
import type { ModelItem, ModelListParams, PageResult } from './types'

/** 流程定义列表接口路径（T-06 新增后端 GET /api/models） */
export const MODELS_ENDPOINT = '/api/models'

/**
 * 分页查询流程定义列表。
 *
 * <p>走 T-07 请求层：自动携带 Session Cookie、注入 AJAX 头、
 * 会话过期跳登录、业务/网络错误统一提示。返回的是后端 Result 解包后的 data
 * （即 {@link PageResult}），其中每个元素为 {@link ModelItem}。</p>
 *
 * @param params 筛选与分页参数（字段直接映射后端 ModelListQuery）
 * @returns 流程定义分页结果
 */
export function listModels(params: ModelListParams = {}): Promise<PageResult<ModelItem>> {
  return get<PageResult<ModelItem>>(MODELS_ENDPOINT, params)
}
