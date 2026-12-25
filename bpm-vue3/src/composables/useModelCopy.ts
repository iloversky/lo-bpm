import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { ModelItem } from '@/api/types'
import { copyDesignerModel } from '@/api/designer'

/** 复制表单状态：源流程只读，系统别/名称/描述可编辑 */
export interface ModelCopyForm {
  sourceModelId: number | null
  sourceModelName: string
  /** 源模型格式标识（'bpmn2'=新版设计器） */
  sourceCategory?: string | null
  systemId: string
  modelName: string
  modelDesc: string
}

/** 复制成功回调：成功后由调用方刷新列表并清理选中行 */
export type CopySuccessHandler = () => void

/**
 * 复制新增流程定义逻辑（T-13，新版 `/api/designer/**` 口径）。
 *
 * <p>流程：选中行预填 → 本地必填校验 → `POST /api/designer/models/{id}/copy`
 * 一步完成"复制 XML + 重写流程定义 id + 新建模型"（重名与格式校验都在后端做）
 * → 成功回调刷新列表 + 跳转设计器编辑态。业务错误文案原样抛给组件展示。</p>
 */
export function useModelCopy(onSuccess?: CopySuccessHandler) {
  const router = useRouter()
  const visible = ref(false)
  const submitting = ref(false)
  const form = reactive<ModelCopyForm>({
    sourceModelId: null,
    sourceModelName: '',
    sourceCategory: null,
    systemId: '',
    modelName: '',
    modelDesc: ''
  })

  /** 打开弹层：按旧页面 readycopyProc 的规则预填源流程与"_copy"名称 */
  function open(row: ModelItem): void {
    form.sourceModelId = row.modelId
    form.sourceModelName = row.modelName
    form.sourceCategory = row.category ?? null
    form.systemId = row.systemId === null ? '' : String(row.systemId)
    form.modelName = `${row.modelName}_copy`
    form.modelDesc = ''
    visible.value = true
  }

  /** 关闭弹层 */
  function close(): void {
    visible.value = false
  }

  /** 本地必填校验，返回错误文案或 null */
  function validate(): string | null {
    if (form.sourceModelId === null) return '请选择一条记录'
    if (!form.systemId) return '请选择系统别'
    if (!form.modelName.trim()) return '请输入流程名称'
    return null
  }

  /** 提交复制：成功返回新 modelId 并跳转设计器；失败抛 Error（文案可直接展示） */
  async function submit(): Promise<string> {
    const localError = validate()
    if (localError) {
      throw new Error(localError)
    }

    submitting.value = true
    try {
      // validate 已保证非空；此处断言供 TypeScript 收窄类型
      const sourceModelId = form.sourceModelId as number
      const newId = await copyDesignerModel(sourceModelId, {
        name: form.modelName.trim(),
        description: form.modelDesc.trim(),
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