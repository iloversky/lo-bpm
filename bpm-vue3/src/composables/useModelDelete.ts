import { ref } from 'vue'
import type { ModelItem } from '@/api/types'
import {
  LEGACY_DELETE_SUCCESS,
  LEGACY_SUCCESS,
  checkModelStat,
  deleteModel,
  joinModelIdAndName
} from '@/api/legacy'

/** 列表 depStatus 中表示“已部署”的取值，与后端 ModelVo.depStatus 契约一致 */
const DEPLOYED_STATUS = '1'

/** 已部署流程禁止删除，文案与旧页面 ProcDefManage.html 保持一致 */
export const DEPLOYED_DELETE_ERROR = '流程已部署无法删除，请先下线该流程！'

/**
 * 删除流程定义逻辑（T-15）。
 *
 * <p>对齐旧页面 deleteModel()：本地先用列表状态拦截已部署流程，再按 AC-02.6
 * 调 `/procOperate/checkModelStat`（ifDelete=true, ifDeployed=true）做服务端复核，
 * 最后调存量 `/procOperate/deleteModel`。后端成功返回固定文本“删除成功！”，
 * 业务失败返回中文错误串；业务错误原样抛出，组件层展示，刷新由调用方负责。</p>
 *
 * <p>冒号参数统一由 joinModelIdAndName 生成（AC-02.3）；请求层网络/会话异常仍由
 * T-10 统一提示，不在本层重复弹窗。</p>
 */
export function useModelDelete() {
  const submitting = ref(false)

  /** 校验并删除；成功返回后端文本，失败抛 Error（文案可直接展示） */
  async function remove(row: ModelItem): Promise<string> {
    if (row.depStatus === DEPLOYED_STATUS) {
      throw new Error(DEPLOYED_DELETE_ERROR)
    }

    submitting.value = true
    try {
      const modelIdAndName = joinModelIdAndName(row.modelId, row.modelName)
      const checkResult = await checkModelStat(modelIdAndName, true, true)
      if (checkResult !== LEGACY_SUCCESS) {
        throw new Error(checkResult || '流程状态校验失败')
      }

      const result = (await deleteModel(modelIdAndName)).trim()
      // 兼容后端固定文案；'success' 仅作为旧接口风格兜底，不改变后端契约
      if (result !== LEGACY_DELETE_SUCCESS && result !== LEGACY_SUCCESS) {
        throw new Error(result || '删除失败')
      }
      return result
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    remove
  }
}
