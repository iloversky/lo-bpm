import { ref } from 'vue'
import type { ModelItem } from '@/api/types'
import { exportDesignerModel } from '@/api/designer'
import { triggerBlobDownload } from '@/utils/download'

/**
 * 导出流程定义 `.bpmn20.xml`（T-19，新版 `/api/designer/**` 口径）。
 *
 * <p>直接 `GET /api/designer/models/{id}/export` 取 blob 并触发浏览器下载；
 * 后缀名为 `.bpmn20.xml`，可被流程设计器"导入"重新使用。业务错误由请求层
 * 抛出（文案可直接展示），请求层网络/会话异常仍由 T-10 统一提示。</p>
 */
export function useModelExport() {
  const submitting = ref(false)

  /** 下载流程定义文件；成功返回下载文件名，失败抛 Error（文案可直接展示） */
  async function exportFlow(row: ModelItem): Promise<string> {
    submitting.value = true
    try {
      const file = await exportDesignerModel(row.modelId, row.modelName)
      triggerBlobDownload(file.blob, file.filename)
      return file.filename
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    exportFlow
  }
}