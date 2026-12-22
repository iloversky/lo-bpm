import { ref } from 'vue'
import type { ModelItem } from '@/api/types'
import {
  LEGACY_OFFLINE_SUCCESS,
  LEGACY_SUCCESS,
  joinModelIdAndName,
  offlineModel
} from '@/api/legacy'

/** 列表 depStatus 中表示“已部署”的取值，与后端 ModelVo.depStatus 契约一致 */
const DEPLOYED_STATUS = '1'

/** 未部署流程禁止下线，文案与旧页面 ProcDefManage.html 保持一致 */
export const UNDEPLOYED_OFFLINE_ERROR = '只有已部署的流程才能下线！'

/** 有运行实例禁止下线，文案与后端 offlineModelById 抛出的 BusinessException 一致 */
export const RUNNING_OFFLINE_ERROR = '该流程有正在运行中的实例，无法下线！'

/**
 * 下线流程定义逻辑（T-17）。
 *
 * <p>对齐旧页面 offlineModel()：本地先拦截未部署流程，再按列表的 instCount
 * 拦截有运行中实例的流程，确认后调存量 `/procOperate/offlineModel`。
 * 后端成功返回固定文本“下线成功！”，业务失败返回中文串；业务错误原样抛出
 * 交给组件层展示，刷新由调用方负责。</p>
 *
 * <p>不调用 `checkModelStat`：后端 `checkModelStatById` 的 `ifDelete` 参数未被使用，
 * `ifDeployed=true` 的语义是“禁止已部署”，与下线的目标（已部署流程）相反，
 * 无法承担“有实例禁止”校验；真正的约束在后端 `offlineModelById`
 * （findTaskByModelId > 0 拒绝），前端本地拦截只为友好提示。</p>
 *
 * <p>冒号参数统一由 joinModelIdAndName 生成（AC-02.3）；请求层网络/会话异常
 * 仍由 T-10 统一提示，不在本层重复弹窗。</p>
 */
export function useModelOffline() {
  const submitting = ref(false)

  /** 校验并下线；成功返回后端文本，失败抛 Error（文案可直接展示） */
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
      const modelIdAndName = joinModelIdAndName(row.modelId, row.modelName)
      const result = (await offlineModel(modelIdAndName)).trim()
      // 兼容后端固定文案；'success' 仅作为旧接口风格兜底，不改变后端契约
      if (result !== LEGACY_OFFLINE_SUCCESS && result !== LEGACY_SUCCESS) {
        throw new Error(result || '下线失败')
      }
      return result
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    offline
  }
}
