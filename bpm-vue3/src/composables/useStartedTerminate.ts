import { ref } from 'vue'
import { terminateStarted } from '@/api/task'
import type { StartedItem } from '@/api/types'

/** 终止流程失败兜底文案 */
export const DEFAULT_TERMINATE_ERROR = '终止流程失败'
/** 终止原因必填提示 */
export const TERMINATE_REASON_REQUIRED = '请填写终止原因'

/**
 * 我的发起「终止流程」逻辑（U-13）。
 *
 * <p>调用新增接口 POST /api/my/terminate（后端校验登录人=发起人且实例未结束），
 * 不改存量 /api/v1/flow/process-instances/{procInstId}。本地校验实例号与终止原因必填；失败中文原因写入 terminateError。</p>
 */
export function useStartedTerminate() {
  const terminating = ref(false)
  const terminateError = ref<string | null>(null)

  /**
   * 终止指定实例。成功返回 true；失败把中文原因写入 terminateError 并返回 false。
   */
  async function terminate(row: StartedItem, reason: string): Promise<boolean> {
    if (terminating.value) return false
    terminateError.value = null
    const procInstId = (row?.procInstId ?? '').trim()
    if (!procInstId) {
      terminateError.value = '缺少流程实例号，无法终止'
      return false
    }
    const comment = (reason ?? '').trim()
    if (!comment) {
      terminateError.value = TERMINATE_REASON_REQUIRED
      return false
    }
    terminating.value = true
    try {
      const result = await terminateStarted(procInstId, comment)
      if (!result.ok) {
        terminateError.value = result.message || DEFAULT_TERMINATE_ERROR
        return false
      }
      return true
    } catch (err) {
      terminateError.value = err instanceof Error ? err.message : DEFAULT_TERMINATE_ERROR
      return false
    } finally {
      terminating.value = false
    }
  }

  /** 重置终止错误与状态（关闭弹窗时调用） */
  function reset(): void {
    terminateError.value = null
    terminating.value = false
  }

  return { terminating, terminateError, terminate, reset }
}
