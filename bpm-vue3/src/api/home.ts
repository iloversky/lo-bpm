import { requestRaw } from '@/utils/request'
import { normalizeTaskResponse } from './task'
import type { HomeSummary, TaskResult } from './types'

/**
 * 首页工作台接口适配层（U-18）。
 *
 * <p>只封装新增的 GET /api/home/summary；沿用任务接口的归一化契约
 * {@link TaskResult}，页面只消费 {ok,data,message}，不直接解析 code。</p>
 */

/** 首页接口路径 */
export const HOME_ENDPOINTS = {
  SUMMARY: '/api/home/summary'
} as const

/** 首页查询范围 */
export type HomeScope = 'mine' | 'all'

/**
 * 查询首页聚合数据（统计 + 超时待办 + 图表）。
 *
 * @param scope mine=本人（默认）/ all=全局（后端白名单校验）
 */
export function getHomeSummary(scope: HomeScope = 'mine'): Promise<TaskResult<HomeSummary>> {
  return requestRaw({
    method: 'GET',
    url: HOME_ENDPOINTS.SUMMARY,
    params: { scope }
  }).then((response) => normalizeTaskResponse<HomeSummary>(response.data as unknown))
}
