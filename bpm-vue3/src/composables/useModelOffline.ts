import { ref } from 'vue'
import type { ModelItem } from '@/api/types'
import { offlineDesignerModel } from '@/api/designer'

/** 列表 depStatus 中表示“已部署”的取值，与后端 ModelVo.depStatus 契约一致 */
const DEPLOYED_STATUS = '1'

/** 未部署流程禁止下线，文案与旧页面 ProcDefManage.html 保持一致 */
export const UNDEPLOYED_OFFLINE_ERROR = '只有已部署的流程才能下线！'

/** 有运行实例禁止下线，文案与后端 offlineModelById 抛出的 BusinessException 一致 */
export const RUNNING_OFFLINE_ERROR = '该流程有正在运行中的实例，无法下线！'

/** 下线成功的固定文案（与旧页面提示保持一致） */
export const OFFLINE_SUCCESS = '下线成功！'

/**
 * 下线流程定义逻辑（T-17，新版 `/api/designer/**` 口径）。
 *
 * <p>本地先拦截未部署流程与有运行中实例的流程（友好提示），再调
 * `POST /api/designer/models/{id}/offline`；真正约束在后端
 * （findTaskByModelId > 0 拒绝下线，删除 deployment 并回写未部署状态）。</p>
 */
export function useModelOffline() {
  const submitting = ref(false)

  /** 校验并下线；成功返回固定文案，失败抛 Error（文案可直接展示） */
  async function offline(row: ModelItem): Promise<string> {
    if (row.depStatus !== DEPLOYED_STATUS) {
      throw new Error(UNDEPLOYED_OFFLINE_ERROR)
    }

    const instCount = Number(row.instCount ?? 0)
    if (Number.isFinite(instCount) && instCount > 0) {
      throw new Error(RUNNING_OFFLINE_ERROR)
    }

    submitting.value = true
    try {
      await offlineDesignerModel(row.modelId)
      return OFFLINE_SUCCESS
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    offline
  }
}