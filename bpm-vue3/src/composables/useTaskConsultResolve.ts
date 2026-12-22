import { ref } from 'vue'
import { consultResolve } from '@/api/task'
import type { TaskResult, TodoItem } from '@/api/types'

/** 是否显示「委派完成」按钮：被委派（PENDING）且当前处理人不是原委派人 */
export function canResolveDelegation(
  item: Pick<TodoItem, 'delegationState' | 'owner' | 'assignee'>,
  currentUser?: string | null
): boolean {
  if ((item.delegationState ?? '').toUpperCase() !== 'PENDING') return false
  const owner = (item.owner ?? '').trim()
  if (!owner) return false
  const current = (currentUser ?? '').trim()
  if (current && owner === current) return false
  return true
}

export const DELEGATION_RESOLVE_DEFAULT_ERROR = '委派完成失败'

/** 被委派人完成委派任务（Q-04） */
export function useTaskConsultResolve() {
  const resolving = ref(false)
  const resolveError = ref<string | null>(null)

  async function resolve(row: TodoItem, opinion: string): Promise<boolean> {
    if (resolving.value) return false
    const taskId = (row.taskId ?? '').trim()
    if (!taskId) {
      resolveError.value = '缺少任务信息，无法完成委派'
      return false
    }
    const text = (opinion ?? '').trim()
    if (!text) {
      resolveError.value = '请填写委派意见'
      return false
    }
    resolving.value = true
    resolveError.value = null
    try {
      const result: TaskResult<unknown> = await consultResolve({
        taskId,
        variables: { comment: text }
      })
      if (!result.ok) {
        resolveError.value = result.message || DELEGATION_RESOLVE_DEFAULT_ERROR
        return false
      }
      return true
    } catch (err) {
      resolveError.value = err instanceof Error ? err.message : DELEGATION_RESOLVE_DEFAULT_ERROR
      return false
    } finally {
      resolving.value = false
    }
  }

  function reset(): void {
    resolveError.value = null
  }

  return { resolving, resolveError, resolve, reset }
}
