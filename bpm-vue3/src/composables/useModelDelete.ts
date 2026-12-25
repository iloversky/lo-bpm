import { ref } from 'vue'
import type { ModelItem } from '@/api/types'
import { deleteDesignerModel, getDesignerModelStat } from '@/api/designer'

/** 列表 depStatus 中表示“已部署”的取值，与后端 ModelVo.depStatus 契约一致 */
const DEPLOYED_STATUS = '1'

/** 已部署流程禁止删除，文案与旧页面 ProcDefManage.html 保持一致 */
export const DEPLOYED_DELETE_ERROR = '流程已部署无法删除，请先下线该流程！'

/** 删除成功的固定文案（与旧页面提示保持一致） */
export const DELETE_SUCCESS = '删除成功！'

/**
 * 删除流程定义逻辑（T-15，新版 `/api/designer/**` 口径）。
 *
 * <p>流程：本地先用列表状态拦截已部署流程 → `GET /api/designer/models/{id}/stat`
 * 做服务端复核（deployed 为 true 时拒绝）→ `DELETE /api/designer/models/{id}`。
 * 业务错误由请求层抛出（文案可直接展示），刷新由调用方负责。</p>
 */
export function useModelDelete() {
  const submitting = ref(false)

  /** 校验并删除；成功返回固定文案，失败抛 Error（文案可直接展示） */
  async function remove(row: ModelItem): Promise<string> {
    if (row.depStatus === DEPLOYED_STATUS) {
      throw new Error(DEPLOYED_DELETE_ERROR)
    }

    submitting.value = true
    try {
      const stat = await getDesignerModelStat(row.modelId)
      if (stat.deployed) {
        throw new Error(DEPLOYED_DELETE_ERROR)
      }
      await deleteDesignerModel(row.modelId)
      return DELETE_SUCCESS
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    remove
  }
}