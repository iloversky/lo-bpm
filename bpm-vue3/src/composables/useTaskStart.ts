import { computed, ref } from 'vue'
import type { SelectOption } from 'naive-ui'
import { listProcessDefs, startProc } from '@/api/task'
import type { ProcessDefItem } from '@/api/types'

/** 加载可发起流程失败兜底 */
export const DEFAULT_DEFS_ERROR = '加载可发起流程失败'
/** 启动流程失败兜底 */
export const DEFAULT_START_ERROR = '启动流程失败'
/** 没有已部署流程时的提示 */
export const NO_PROCESS_DEFS_ERROR = '暂无可发起的已部署流程'

/** 启动流程表单载荷（U-12） */
export interface StartProcessPayload {
  /** 流程定义 key（来自 /api/process-defs，直接作为 startProc 的 procDefId） */
  procDefKey: string
  /** 业务单号 */
  busKey: string
  /** 流程变量（动态键值对） */
  variables: Record<string, string>
}

/**
 * 已部署流程定义 → 下拉选项：value=key，label=`名称（v版本）`，缺名称用 key，同 key 去重。
 */
export function processDefsToOptions(defs: ProcessDefItem[]): SelectOption[] {
  const options: SelectOption[] = []
  const seen = new Set<string>()
  for (const def of defs ?? []) {
    const key = (def?.key ?? '').trim()
    if (!key || seen.has(key)) continue
    seen.add(key)
    const name = (def?.name ?? '').trim() || key
    const version = def?.version === null || def?.version === undefined ? '' : String(def.version).trim()
    options.push({ label: version ? `${name}（v${version}）` : name, value: key })
  }
  return options
}

/**
 * 我的发起「启动流程」逻辑（U-12）。
 *
 * <p>弹窗打开时调 GET /api/process-defs 取已部署流程（下拉传 key）；确认后调
 * GET /api/v1/flow/process-instances（procDefId=key、busKey、variables 序列化由适配层处理）。
 * 校验：流程必选、业务单号必填；变量键去空格、忽略空行；失败中文错误原样写入 startError。</p>
 */
export function useTaskStart() {
  const starting = ref(false)
  const loadingDefs = ref(false)
  const defsError = ref<string | null>(null)
  const startError = ref<string | null>(null)
  const processDefs = ref<ProcessDefItem[]>([])

  const processOptions = computed<SelectOption[]>(() => processDefsToOptions(processDefs.value))

  /** 加载已部署流程定义选项 */
  async function loadProcessDefs(): Promise<void> {
    loadingDefs.value = true
    defsError.value = null
    try {
      const result = await listProcessDefs()
      if (!result.ok) {
        defsError.value = result.message || DEFAULT_DEFS_ERROR
        return
      }
      const list = Array.isArray(result.data) ? (result.data as ProcessDefItem[]) : []
      processDefs.value = list
      if (processOptions.value.length === 0) {
        defsError.value = NO_PROCESS_DEFS_ERROR
      }
    } catch (err) {
      defsError.value = err instanceof Error ? err.message : DEFAULT_DEFS_ERROR
    } finally {
      loadingDefs.value = false
    }
  }

  /** 执行启动流程；成功返回 true，失败把中文原因写入 startError */
  async function start(payload: StartProcessPayload): Promise<boolean> {
    if (starting.value) return false
    startError.value = null
    const procDefKey = (payload?.procDefKey ?? '').trim()
    const busKey = (payload?.busKey ?? '').trim()
    if (!procDefKey) {
      startError.value = '请选择要启动的流程'
      return false
    }
    if (!busKey) {
      startError.value = '请填写业务单号'
      return false
    }
    const variables: Record<string, string> = {}
    Object.entries(payload?.variables ?? {}).forEach(([rawKey, rawValue]) => {
      const key = rawKey.trim()
      if (!key) return
      variables[key] = rawValue === null || rawValue === undefined ? '' : String(rawValue).trim()
    })
    starting.value = true
    try {
      const result = await startProc({ procDefId: procDefKey, busKey, variables })
      if (!result.ok) {
        startError.value = result.message || DEFAULT_START_ERROR
        return false
      }
      return true
    } catch (err) {
      startError.value = err instanceof Error ? err.message : DEFAULT_START_ERROR
      return false
    } finally {
      starting.value = false
    }
  }

  /** 重置启动错误与状态（关闭弹窗时调用） */
  function reset(): void {
    startError.value = null
    starting.value = false
  }

  return {
    starting,
    loadingDefs,
    defsError,
    startError,
    processDefs,
    processOptions,
    loadProcessDefs,
    start,
    reset
  }
}
