import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { listSystems } from '@/api/system'
import type { SystemItem } from '@/api/types'

/** Naive UI 下拉选项结构（NSelect options） */
export interface SystemOption {
  label: string
  value: string
}

/** 字典加载失败时的兜底提示 */
const DEFAULT_DICT_ERROR = '系统别字典加载失败'

/**
 * 系统别字典 store（T-09）。
 *
 * <p>全局缓存一次加载结果，避免列表页/设计器等多个消费方重复请求：
 * - ensureLoaded：已加载直接返回，正在加载复用同一请求（并发去重），失败后允许再次调用重试；
 * - refresh：强制重新拉取（正在加载时复用在途请求，避免竞态）；
 * - 错误在 store 内记录到 error 状态并向组件返回已有数据，组件无需散落 try-catch。</p>
 */
export const useDictStore = defineStore('dict', () => {
  /** 系统别字典数据 */
  const systems = ref<SystemItem[]>([])
  /** 是否正在加载 */
  const loading = ref(false)
  /** 是否已成功加载过 */
  const loaded = ref(false)
  /** 最近一次加载错误（成功加载后清空） */
  const error = ref<string | null>(null)

  /** 在途请求，用于并发去重 */
  let inFlight: Promise<SystemItem[]> | null = null

  /** Naive UI 下拉选项，value 为系统 id 字符串 */
  const options = computed<SystemOption[]>(() =>
    systems.value.map((item) => ({ label: item.sysName, value: item.id }))
  )

  /**
   * 发起一次加载（内部统一处理状态与错误）。
   *
   * @returns 系统别列表（失败时返回已有数据，可能为空）
   */
  function load(): Promise<SystemItem[]> {
    if (inFlight) {
      return inFlight
    }
    loading.value = true
    error.value = null

    inFlight = listSystems()
      .then((data) => {
        systems.value = Array.isArray(data) ? data : []
        loaded.value = true
        return systems.value
      })
      .catch((err: unknown) => {
        error.value = err instanceof Error ? err.message : DEFAULT_DICT_ERROR
        // 失败不标记为已加载，下一次 ensureLoaded 可重试
        loaded.value = false
        return systems.value
      })
      .finally(() => {
        loading.value = false
        inFlight = null
      })

    return inFlight
  }

  /**
   * 确保字典已加载（幂等）。
   *
   * @returns 系统别列表
   */
  function ensureLoaded(): Promise<SystemItem[]> {
    if (loaded.value || inFlight) {
      return inFlight ?? Promise.resolve(systems.value)
    }
    return load()
  }

  /**
   * 强制刷新字典。
   *
   * @returns 系统别列表
   */
  function refresh(): Promise<SystemItem[]> {
    return load()
  }

  return {
    systems,
    loading,
    loaded,
    error,
    options,
    ensureLoaded,
    refresh
  }
})
