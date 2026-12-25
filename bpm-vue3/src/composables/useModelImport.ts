import { ref } from 'vue'
import { IMPORT_MAX_FILE_SIZE, importDesignerModel } from '@/api/designer'

/** 未选择系统别时的提示文案 */
export const IMPORT_SYSTEM_REQUIRED = '请选择系统别'
/** 未选择文件时的提示文案 */
export const IMPORT_FILE_REQUIRED = '请选择要导入的 .bpmn 文件'
/** 扩展名不合规，文案与后端 importModel 的 BusinessException 一致 */
export const IMPORT_EXT_ERROR = '导入失败！文件名必须为.bpmn格式'
/** 文件超过前端上限时的提示文案 */
export const IMPORT_SIZE_ERROR = '导入失败！文件大小不能超过 10MB'

/**
 * 导入文件名预校验（纯函数，AC-02.5 的前端第一轮校验）。
 *
 * <p>后端只校验 `endsWith(".bpmn20.xml") || endsWith(".bpmn")`，
 * 这里对齐同样的扩展名约束，并额外拒绝带路径分隔符的名称。
 * 返回可直接展示的错误文案，通过时返回 null。</p>
 */
export function validateImportFileName(name: string): string | null {
  if (!name || !name.trim()) return IMPORT_FILE_REQUIRED
  if (name.includes('/') || name.includes('\\')) return IMPORT_EXT_ERROR
  if (!name.endsWith('.bpmn20.xml') && !name.endsWith('.bpmn')) return IMPORT_EXT_ERROR
  return null
}

/**
 * 导入流程定义逻辑（T-18，新版 `/api/designer/**` 口径）。
 *
 * <p>选择系统别 + .bpmn/.bpmn20.xml 文件后，前端读取文件文本，作为 JSON 的 xml
 * 字段提交到 `POST /api/designer/models/import`（不再走 multipart + 服务端 forward）。
 * AC-02.5 要求前端先做一轮格式与名称校验，本层集中系统别必选、文件必选、
 * 扩展名、大小四项；后端校验结果由请求层抛出，成功返回固定文案。</p>
 *
 * <p>请求层网络/会话异常仍由 T-10 统一提示，不在本层重复弹窗。</p>
 */
export function useModelImport() {
  const submitting = ref(false)

  /** 校验并导入；成功返回后端 resMsg，失败抛 Error（文案可直接展示） */
  async function submit(systemId: string, file: File | null): Promise<string> {
    if (!systemId) {
      throw new Error(IMPORT_SYSTEM_REQUIRED)
    }
    if (!file) {
      throw new Error(IMPORT_FILE_REQUIRED)
    }
    const nameError = validateImportFileName(file.name)
    if (nameError) {
      throw new Error(nameError)
    }
    if (file.size > IMPORT_MAX_FILE_SIZE) {
      throw new Error(IMPORT_SIZE_ERROR)
    }

    const numericSystemId = Number(systemId)
    if (!Number.isFinite(numericSystemId) || numericSystemId <= 0) {
      throw new Error(IMPORT_SYSTEM_REQUIRED)
    }
    submitting.value = true
    try {
      const xml = await file.text()
      const name = file.name.replace(/\.bpmn20\.xml$/i, '').replace(/\.bpmn$/i, '').trim()
      await importDesignerModel({
        name: name || undefined,
        fileName: file.name,
        systemId: numericSystemId,
        xml
      })
      return '导入成功！'
    } finally {
      submitting.value = false
    }
  }

  return {
    submitting,
    submit
  }
}

