import { ref } from 'vue'
import type { ModelItem } from '@/api/types'
import { LEGACY_SUCCESS, checkModelStat, exportModel, joinModelIdAndName } from '@/api/legacy'
import { exportDesignerModel } from '@/api/designer'
import { triggerBlobDownload } from '@/utils/download'

/** 导出前状态校验失败（后端返回空串）时的兜底文案 */
export const EXPORT_STAT_ERROR = '流程状态校验失败，无法导出'

/**
 * 导出流程定义 `.bpmn`（T-19）。
 *
 * <p>对齐旧页面 exportModel()：先用 `checkModelStat(modelIdAndName, true, false)`
 * 校验流程存在（后端导出接口内部吞异常并返回空响应体，必须前置校验才能给出
 * 明确中文错误），校验通过后 GET `/procOperate/exportModel` 取 blob 并触发浏览器下载。
 * 冒号参数统一由 joinModelIdAndName 生成（AC-02.3）；中文错误原样抛出交给组件展示，
 * 请求层网络/会话异常仍由 T-10 统一提示。</p>
 */
export function useModelExport() {
  const submitting = ref(false)

  /** 状态校验并下载；成功返回下载文件名，失败抛 Error（文案可直接展示） */
  async function exportFlow(row: ModelItem): Promise<string> {
    submitting.value = true
    try {
      if (row.category === 'bpmn2') {
        const file = await exportDesignerModel(row.modelId, row.modelName)
        triggerBlobDownload(file.blob, file.filename)
        return file.filename
      }
      const modelIdAndName = joinModelIdAndName(row.modelId, row.modelName)
      const stat = (await checkModelStat(modelIdAndName, true, false)).trim()
      if (stat !== LEGACY_SUCCESS) {
        throw new Error(stat || EXPORT_STAT_ERROR)
      }
      const file = await exportModel(modelIdAndName, row.modelName)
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

