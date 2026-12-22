import { useRouter } from 'vue-router'
import type { ModelItem } from '@/api/types'
import { resolveModelDesignerRoute } from '@/utils/designerRollout'

/**
 * 查看流程图入口逻辑（T-20）。
 *
 * <p>对齐旧页面 showPic()：旧页整页跳转 `/procOperate/showModelPic?modelIdAndName=id:name`，
 * 后端该接口只是 `redirect:/modeler2?modelId=xxx`（只读查看态）。SPA 已能自行完成同等跳转，
 * 无需再发一次请求：直接进 `/designer?modelId=xxx&mode=view`，由 Designer 壳把 iframe
 * 指向 `/modeler2?modelId=xxx`。</p>
 *
 * <p>查看不做状态校验（已部署/有运行实例均可查看，与旧页一致），也不经过
 * checkModelStat。modelId 由列表行提供，缺失时抛出可展示的中文错误。</p>
 */
export function useModelView() {
  const router = useRouter()

  /** 进入查看态；modelId 缺失时抛 Error */
  function view(row: ModelItem): void {
    if (!Number.isFinite(row.modelId)) {
      throw new Error('流程缺少模型 ID，无法查看流程图')
    }
    void router.push(resolveModelDesignerRoute('view', row.modelId, row.category))
  }

  return {
    view
  }
}
