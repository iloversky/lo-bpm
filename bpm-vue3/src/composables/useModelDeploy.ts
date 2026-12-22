import { ref } from 'vue'
import type { ModelItem } from '@/api/types'
import {
  LEGACY_DEPLOY_SUCCESS,
  LEGACY_SUCCESS,
  deployModels,
  joinModelIdAndName
} from '@/api/legacy'

/** 列表 depStatus 中表示“已部署”的取值，与后端 ModelVo.depStatus 契约一致 */
const DEPLOYED_STATUS = '1'

/** 已部署流程禁止再次部署，文案与旧页面 ProcDefManage.html 保持一致 */
export const DEPLOYED_DEPLOY_ERROR = '流程已在部署状态！'

/** 未选中任何流程时的提示文案 */
export const DEPLOY_EMPTY_ERROR = '请选择要部署的流程'

/**
 * 批量部署流程定义逻辑（T-16）。
 *
 * <p>对齐旧页面 deployModel()：先本地拦截已部署流程（不进入确认弹层），
 * 再把选中行的 `id:name` 用英文逗号拼接，调存量 `/procOperate/deployModels`。
 * 后端成功返回固定文本“部署成功！”，业务失败（XML 错误 / BusinessException）
 * 返回中文错误串；业务错误原样抛出交给组件层展示，刷新由调用方负责。</p>
 *
 * <p>冒号参数统一由 joinModelIdAndName 生成（AC-02.3）；部署不改变状态约束，
 * 故不额外调用 checkModelStat（旧页部署同样只做本地已部署判断）。
 * 请求层网络/会话异常仍由 T-10 统一提示，不在本层重复弹窗。</p>
 */
export function useModelDeploy() {
  const submitting = ref(false)

  /** 校验并批量部署；成功返回后端文本，失败抛 Error（文案可直接展示） */
  async function deploy(rows: ModelItem[]): Promise<string> {
    if (rows.length === 0) {
      throw new Error(DEPLOY_EMPTY_ERROR)
    }
    if (rows.some((row) => row.depStatus === DEPLOYED_STATUS)) {
      throw new Error(DEPLOYED_DEPLOY_ERROR)
    }

    submitting.value = true
    try {
      const modelIds = rows
        .map((row) => joinModelIdAndName(row.modelId, row.modelName))
        .join(',')
      const result = (await deployModels(modelIds)).trim()
      // 兼容后端固定文案；'success' 仅作为旧接口风格兜底，不改变后端契约
      if (result !== LEGACY_DEPLOY_SUCCESS && result !== LEGACY_SUCCESS) {
        throw new Error(result || '部署失败')
      }
      return result
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    deploy
  }
}
