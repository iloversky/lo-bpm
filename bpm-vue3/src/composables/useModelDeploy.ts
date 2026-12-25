import { ref } from 'vue'
import type { ModelItem } from '@/api/types'
import { deployDesignerModel } from '@/api/designer'

/** 列表 depStatus 中表示“已部署”的取值，与后端 ModelVo.depStatus 契约一致 */
const DEPLOYED_STATUS = '1'

/** 已部署流程禁止再次部署，文案与旧页面 ProcDefManage.html 保持一致 */
export const DEPLOYED_DEPLOY_ERROR = '流程已在部署状态！'

/** 未选中任何流程时的提示文案 */
export const DEPLOY_EMPTY_ERROR = '请选择要部署的流程'

/** 部署成功的固定文案（与旧页面提示保持一致） */
export const DEPLOY_SUCCESS = '部署成功！'

/**
 * 批量部署流程定义逻辑（T-16，新版 `/api/designer/**` 口径）。
 *
 * <p>先本地拦截已部署流程（不进入确认弹层），再逐条调用
 * `POST /api/designer/models/{id}/deploy`（后端按模型 XML 直接部署）。
 * 任一条失败即中断并抛出带流程名的错误，避免"部分成功却提示成功"。</p>
 */
export function useModelDeploy() {
  const submitting = ref(false)

  /** 校验并批量部署；成功返回固定文案，失败抛 Error（文案可直接展示） */
  async function deploy(rows: ModelItem[]): Promise<string> {
    if (rows.length === 0) {
      throw new Error(DEPLOY_EMPTY_ERROR)
    }
    if (rows.some((row) => row.depStatus === DEPLOYED_STATUS)) {
      throw new Error(DEPLOYED_DEPLOY_ERROR)
    }

    submitting.value = true
    try {
      for (const row of rows) {
        try {
          await deployDesignerModel(row.modelId)
        } catch (error) {
          const reason = error instanceof Error ? error.message : String(error)
          throw new Error(`「${row.modelName}」部署失败：${reason}`)
        }
      }
      return DEPLOY_SUCCESS
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    deploy
  }
}