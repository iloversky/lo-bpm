import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  LEGACY_SUCCESS,
  checkDupProcName
} from '@/api/legacy'
import { createDesignerModel } from '@/api/designer'

/** 新增操作回调：成功后由调用方刷新列表 */
export type CreateSuccessHandler = () => void

/**
 * 新增流程定义逻辑（T-12）。
 *
 * <p>流程：必填校验 → 重名校验（后端返回文本）→ create（302 重定向解析 modelId）
 * → 成功回调刷新列表 + 跳转设计器编辑态。校验失败的错误文案来自后端，
 * 原样抛给组件用 NMessage 展示；错误提示不在此处弹，保持逻辑可测。</p>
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
      const dupResult = await checkDupProcName(modelName, form.systemId)
      if (dupResult !== LEGACY_SUCCESS) {
        throw new Error(dupResult || '流程名称校验失败')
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

