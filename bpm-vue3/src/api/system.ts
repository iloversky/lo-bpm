import { get } from '@/utils/request'
import type { SystemItem } from './types'

/** 系统别字典接口路径（T-09 新增后端 GET /api/systems） */
export const SYSTEMS_ENDPOINT = '/api/systems'

/**
 * 加载系统别字典。
 *
 * <p>走 T-07 请求层：自动携带 Session Cookie、注入 AJAX 头、
 * 会话过期时触发跳登录。返回的是后端 Result 解包后的 data（系统别数组）。</p>
 *
 * @returns 系统别列表
 */
export function listSystems(): Promise<SystemItem[]> {
  return get<SystemItem[]>(SYSTEMS_ENDPOINT)
}
