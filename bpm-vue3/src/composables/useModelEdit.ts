import { ref } from 'vue'
import { useRouter } from 'vue-router'
import type { ModelItem } from '@/api/types'
import { resolveModelDesignerRoute } from '@/utils/designerRollout'

/** 列表 depStatus 中表示“已部署”的取值，与后端 ModelVo.depStatus 契约一致 */
const DEPLOYED_STATUS = '1'

/** 已部署流程禁止编辑，文案与旧页面 ProcDefManage.html 保持一致 */
const DEPLOYED_EDIT_ERROR = '流程已部署无法编辑，请先下线该流程！'

/**
 * 编辑入口逻辑（T-14）。
 *
 * <p>对齐旧页面 editModel()：本地先用列表状态拦截已部署流程，再调存量
 * `/procOperate/checkModelStat`（ifDelete=true, ifDeployed=true）做服务端复核；
 * 校验通过后直接进入 SPA 设计器路由 `/designer?modelId=xxx`。
 * 后端 `/procOperate/editModel` 只做 302 到 `/modeler?modelId=xxx`，
 * SPA 已能自行完成同等跳转，无需再发一次请求。</p>
 *
 * <p>冒号参数统一由 joinModelIdAndName 生成（AC-02.3）；错误文案原样抛出，
 * 由组件用 NMessage 展示，请求层网络/会话异常仍由 T-10 统一提示。</p>
 */
export function useModelEdit() {
  const router = useRouter()
  const submitting = ref(false)

  /** 校验并进入编辑态；失败抛 Error（文案可直接展示） */
  async function edit(row: ModelItem): Promise<void> {
    if (row.depStatus === DEPLOYED_STATUS) {
      throw new Error(DEPLOYED_EDIT_ERROR)
    }

    submitting.value = true
    try {
      void router.push(resolveModelDesignerRoute('edit', row.modelId, row.category))
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    edit
  }
}

