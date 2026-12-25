import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { checkDesignerModelName, createDesignerModel } from '@/api/designer'

/** 新增操作回调：成功后由调用方刷新列表 */
export type CreateSuccessHandler = () => void

/** 流程名称重复时的提示文案（后端同文案，保持前端预校验一致） */
export const CREATE_DUP_NAME_ERROR = '流程名称重复，操作失败！'

/**
 * 新增流程定义逻辑（T-12，新版 `/api/designer/**` 口径）。
 *
 * <p>流程：本地必填校验 → `GET /api/designer/models/check-name` 校验同系统别下重名
 * → `POST /api/designer/models` 建模型（直接返回新模型 id，不再有 302 重定向解析）
 * → 成功回调刷新列表 + 跳转设计器编辑态。错误文案抛给组件用 NMessage 展示。</p>
 */
export function useModelCreate(onSuccess?: CreateSuccessHandler) {
  const router = useRouter()
  const visible = ref(false)
  const submitting = ref(false)
  const form = reactive({ systemId: '', modelName: '', modelDesc: '' })

  /** 打开弹层：重置表单 */
  function open(): void {
    form.systemId = ''
    form.modelName = ''
    form.modelDesc = ''
    visible.value = true
  }

  /** 关闭弹层 */
  function close(): void {
    visible.value = false
  }

  /** 本地必填校验，返回错误文案或 null */
  function validate(): string | null {
    if (!form.systemId) return '请选择系统别'
    if (!form.modelName.trim()) return '请输入流程名称'
    return null
  }

  /**
   * 提交新增：成功返回 modelId 并跳转设计器；失败抛 Error（文案可直接展示）。
   */
  async function submit(): Promise<string> {
    const localError = validate()
    if (localError) {
      throw new Error(localError)
    }

    submitting.value = true
    try {
      const modelName = form.modelName.trim()
      const modelDesc = form.modelDesc.trim()
      const available = await checkDesignerModelName(modelName, form.systemId)
      if (!available) {
        throw new Error(CREATE_DUP_NAME_ERROR)
      }

      const newId = await createDesignerModel({
        name: modelName,
        description: modelDesc,
        systemId: Number(form.systemId)
      })
      const modelId = String(newId)
      visible.value = false
      onSuccess?.()
      void router.push({ name: 'designer', query: { mode: 'edit', modelId } })
      return modelId
    } finally {
      submitting.value = false
    }
  }

  return {
    visible,
    submitting,
    form,
    open,
    close,
    validate,
    submit
  }
}