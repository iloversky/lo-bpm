import { computed, ref } from 'vue'
import type { SelectOption } from 'naive-ui'
import { assignTask, consultTask, listUsers, taskAssign } from '@/api/task'
import type { ParticipantItem, TaskResult, TaskVariables, TodoItem } from '@/api/types'

/** 加签方式：分办 / 委派 / 转办（不含多人并行会签） */
export type ReassignMode = 'assign' | 'consult' | 'taskAssign'

/** 加签方式中文名 */
export const REASSIGN_MODE_LABELS: Record<ReassignMode, string> = {
  assign: '分办',
  consult: '委派',
  taskAssign: '转办'
}

/** 加签方式说明（弹窗展示） */
export const REASSIGN_MODE_DESCRIPTIONS: Record<ReassignMode, string> = {
  assign: '重新指定当前任务的处理人',
  consult: '交他人办理，办结后回到原处理人',
  taskAssign: '把当前任务直接转给他人办理'
}

/** 弹窗统一提示文案（明确口径：不含多人并行会签） */
export function reassignHint(mode: ReassignMode): string {
  return `当前为${REASSIGN_MODE_LABELS[mode]}：${REASSIGN_MODE_DESCRIPTIONS[mode]}；不含多人并行会签`
}

/** 加签弹窗确认载荷 */
export interface ReassignPayload {
  mode: ReassignMode
  nextUser: string
  opinion: string
}

const DEFAULT_LOAD_USERS_ERROR = '加载处理人列表失败'
const DEFAULT_REASSIGN_ERROR = '加签失败'

/** 候选用用户 → 下拉项：label 优先「姓名（账号）」 */
export function usersToOptions(users: ParticipantItem[]): SelectOption[] {
  const options: SelectOption[] = []
  const seen = new Set<string>()
  for (const user of users) {
    const value = (user?.username ?? '').trim()
    if (!value || seen.has(value)) continue
    seen.add(value)
    const realname = (user?.realname ?? '').trim()
    options.push({ label: realname && realname !== value ? `${realname}（${value}）` : value, value })
  }
  return options
}

/**
 * 待办「加签」逻辑（U-07）。
 *
 * <p>按已确认口径提供三种方式：分办（POST /api/v1/flow/tasks/{taskId}/assign）、
 * 委派（POST /api/v1/flow/tasks/{taskId}/delegate）、转办（POST /api/v1/flow/tasks/{taskId}/transfer）。
 * 分办/转办直接换处理人；委派保留原处理人（owner）在办结后交回。
 * 选人候选来自 GET /api/my/users（与登录同源的本地用户）。</p>
 */
export function useTaskReassign() {
  const reassigning = ref(false)
  const reassignError = ref<string | null>(null)
  const users = ref<ParticipantItem[]>([])
  const usersLoading = ref(false)
  const usersError = ref<string | null>(null)
  const userOptions = computed<SelectOption[]>(() => usersToOptions(users.value))

  /** 加载候选用户（关键词可选）；失败写入 usersError，不抛错 */
  async function loadUsers(keyword?: string): Promise<void> {
    usersLoading.value = true
    usersError.value = null
    try {
      const result: TaskResult<unknown[]> = await listUsers(keyword)
      if (!result.ok) {
        usersError.value = result.message || DEFAULT_LOAD_USERS_ERROR
        return
      }
      users.value = Array.isArray(result.data) ? (result.data as ParticipantItem[]) : []
    } catch (err) {
      usersError.value = err instanceof Error ? err.message : DEFAULT_LOAD_USERS_ERROR
    } finally {
      usersLoading.value = false
    }
  }

  /** 执行加签。成功返回 true；失败把中文原因写入 reassignError */
  async function reassign(row: TodoItem, payload: ReassignPayload): Promise<boolean> {
    if (reassigning.value) return false
    const nextUser = (payload.nextUser ?? '').trim()
    if (!nextUser) {
      reassignError.value = '请选择处理人'
      return false
    }
    if (payload.mode !== 'taskAssign') {
      const procInstId = (row.procInstId ?? '').trim()
      const taskId = (row.taskId ?? '').trim()
      if (!procInstId || !taskId) {
        reassignError.value = '缺少流程实例或任务信息，无法加签'
        return false
      }
    } else if (!(row.procInstId ?? '').trim() && !(row.taskId ?? '').trim()) {
      reassignError.value = '缺少流程实例或任务信息，无法转办'
      return false
    }

    reassigning.value = true
    reassignError.value = null
    try {
      const variables: TaskVariables = { comment: payload.opinion ?? '', nextUser }
      let result: TaskResult<unknown>
      if (payload.mode === 'assign') {
        result = await assignTask({ procInstId: row.procInstId!, taskId: row.taskId, variables })
      } else if (payload.mode === 'consult') {
        result = await consultTask({ procInstId: row.procInstId!, taskId: row.taskId, variables })
      } else {
        // 转办接口不走 variables；优先按 taskId 精确定位任务（支持并行多待办），无 taskId 时回退按流程实例
        result = await taskAssign({
          procInstId: row.procInstId ?? '',
          taskId: row.taskId,
          userToId: nextUser
        })
      }
      if (!result.ok) {
        reassignError.value = result.message || DEFAULT_REASSIGN_ERROR
        return false
      }
      return true
    } catch (err) {
      reassignError.value = err instanceof Error ? err.message : DEFAULT_REASSIGN_ERROR
      return false
    } finally {
      reassigning.value = false
    }
  }

  /** 关闭/重置 */
  function reset(): void {
    reassigning.value = false
    reassignError.value = null
  }

  return {
    reassigning,
    reassignError,
    users,
    usersLoading,
    usersError,
    userOptions,
    loadUsers,
    reassign,
    reset
  }
}
