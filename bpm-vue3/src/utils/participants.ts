import type { SelectOption } from 'naive-ui'
import { listUsers } from '@/api/task'
import type { ParticipantItem } from '@/api/types'

/** 系统用户兜底参与人上限：前 10 个用户 */
export const FALLBACK_USER_LIMIT = 10

/**
 * 系统用户 → 下拉选项：value=username、label=realname||username；
 * 按返回顺序去重并截取前 limit 个（后端 listUsers 已按 username 排序）。
 */
export function usersToOptions(users: unknown[], limit: number = FALLBACK_USER_LIMIT): SelectOption[] {
  const options: SelectOption[] = []
  const seen = new Set<string>()
  for (const raw of users ?? []) {
    const user = raw as ParticipantItem | null
    const value = (user?.username ?? '').trim()
    if (!value || seen.has(value)) continue
    seen.add(value)
    const realname = (user?.realname ?? '').trim()
    options.push({ label: realname || value, value })
    if (options.length >= limit) break
  }
  return options
}

/**
 * 加载系统前 10 个用户作为目标节点参与人的兜底选项。
 * 业务失败或异常时返回空数组（不阻断提交/退回主流程）。
 */
export async function loadFallbackUsers(): Promise<SelectOption[]> {
  try {
    const result = await listUsers()
    if (!result.ok) return []
    return usersToOptions(Array.isArray(result.data) ? result.data : [])
  } catch {
    return []
  }
}
