import { computed, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { getHomeSummary, type HomeScope } from '@/api/home'
import { useHomeStore } from '@/stores/home'
import type { HomeChartItem, HomeCounts, HomeSummary, HomeTimeoutTodo, HomeTrendItem } from '@/api/types'

/** 首页加载失败兜底文案 */
export const HOME_LOAD_ERROR = '加载首页数据失败'
/** 非管理员切换全局视图的本地拦截 */
export const HOME_NO_ALL_PERMISSION = '无权查看全局视图'

/** 越权文案特征：后端「无权查看全局超时待办」与前端本地拦截「无权查看全局视图」均含此前缀 */
const SCOPE_DENIED_MARK = '无权查看全局'

const EMPTY_COUNTS: HomeCounts = {
  todo: 0,
  started: 0,
  approved: 0,
  readTodo: 0,
  runningInstances: 0,
  timeoutTotal: 0
}
const EMPTY_CHARTS: HomeSummary['charts'] = {
  bySystem: [],
  byProcess: [],
  trend7d: [],
  timeoutByNode: []
}

/** 判断错误文案是否为「无权查看全局」类越权响应 */
function isScopeDenied(message: string | undefined): boolean {
  return typeof message === 'string' && message.includes(SCOPE_DENIED_MARK)
}

/**
 * 首页工作台数据（U-18）。
 *
 * <p>负责请求、加载态、错误态与本人/全局范围切换；管理员权限由后端返回
 * {@code canViewAll}，前端只据此显示开关，并做一层本地拦截避免越权请求。</p>
 *
 * <p>U-21：范围（scope）是用户偏好而非页面状态，改由首页 store 承载并持久化，
 * 路由切换/刷新页面后回到首页仍保持管理员选的全局视图。若持久化的全局视图
 * 对当前账号不可用（换了账号或权限被收回），收到越权响应后自动降级回「仅本人」
 * 并清除偏好，而不是把首页卡在错误态。</p>
 *
 * <p>U-24：修复范围切换的竞态。原实现「加载中直接 return」会把切换范围的新请求
 * 整个丢掉，随后旧响应覆盖页面，导致统计卡与列表取自两次不同的请求而互相矛盾。
 * 现在改为：同一范围不重复发请求，不同范围允许并发；响应回来时只有「范围仍是
 * 本次请求的范围」才写回，保证页面上的统计与列表永远来自同一次响应。</p>
 */
export function useHomeSummary() {
  const homeStore = useHomeStore()
  const { scope } = storeToRefs(homeStore)
  const summary = ref<HomeSummary | null>(null)
  const loading = ref(false)
  const error = ref<string | null>(null)
  /** 重置/登出时递增：用于丢弃已过期的在途响应 */
  let epoch = 0
  /** 在途请求的范围集合：同一范围不重复发请求，不同范围可并发 */
  const inflightScopes = new Set<HomeScope>()

  const counts = computed<HomeCounts>(() => summary.value?.counts ?? EMPTY_COUNTS)
  const timeoutTodos = computed<HomeTimeoutTodo[]>(() => summary.value?.timeoutTodos ?? [])
  const charts = computed<HomeSummary['charts']>(() => summary.value?.charts ?? EMPTY_CHARTS)
  const bySystem = computed<HomeChartItem[]>(() => charts.value.bySystem)
  const byProcess = computed<HomeChartItem[]>(() => charts.value.byProcess)
  const trend7d = computed<HomeTrendItem[]>(() => charts.value.trend7d)
  const timeoutByNode = computed<HomeChartItem[]>(() => charts.value.timeoutByNode)
  const canViewAll = computed(() => summary.value?.canViewAll === true)

  /**
   * 超时预警总数（U-24）。
   *
   * <p>以后端返回的全量计数为准，并以当前可见列表条数兜底：统计量永远不小于
   * 页面上能看到的条数，从根上杜绝「统计量是 0、列表却有数据」的自相矛盾。
   * 后端 U-24 已保证全量计数与列表同源同口径，此处只是最后一道防线。</p>
   */
  const timeoutCount = computed(() =>
    Math.max(counts.value.timeoutTotal ?? 0, timeoutTodos.value.length)
  )

  /**
   * 加载当前范围的数据；成功返回 true，失败写入中文错误。
   *
   * <p>U-24 并发策略：同一范围已有在途请求时直接复用其结果（不发重复请求）；
   * 不同范围允许并发。响应写回前校验「范围仍是本次请求的范围」，过期的响应
   * 直接丢弃，避免旧数据覆盖新范围。</p>
   */
  async function load(): Promise<boolean> {
    const target = scope.value
    // 同一范围已有在途请求：它的响应会覆盖本次需求，直接复用，不再重复发请求
    if (inflightScopes.has(target)) {
      return false
    }
    inflightScopes.add(target)
    const currentEpoch = epoch
    loading.value = true
    error.value = null
    try {
      let result = await getHomeSummary(target)
      // 范围已变或页面已重置：本次响应作废，交给新请求处理
      if (currentEpoch !== epoch || scope.value !== target) {
        return false
      }
      // 持久化的全局视图对当前账号不可用时自动降级：清偏好 → 改回「仅本人」→ 重试一次
      if ((!result.ok || !result.data) && target === 'all' && isScopeDenied(result.message)) {
        homeStore.setScope('mine')
        result = await getHomeSummary('mine')
        if (currentEpoch !== epoch || scope.value !== 'mine') {
          return false
        }
      }
      if (!result.ok || !result.data) {
        error.value = result.message || HOME_LOAD_ERROR
        return false
      }
      summary.value = result.data
      return true
    } catch (err) {
      if (currentEpoch !== epoch || scope.value !== target) {
        return false
      }
      error.value = err instanceof Error ? err.message : HOME_LOAD_ERROR
      return false
    } finally {
      inflightScopes.delete(target)
      if (currentEpoch === epoch) {
        loading.value = inflightScopes.size > 0
      }
    }
  }

  /** 切换范围：非管理员切 all 时本地拦截，不发请求 */
  async function setScope(next: HomeScope): Promise<boolean> {
    if (next === 'all' && !canViewAll.value) {
      error.value = HOME_NO_ALL_PERMISSION
      return false
    }
    homeStore.setScope(next)
    return load()
  }

  /**
   * 重置页面级数据并丢弃过期响应。
   *
   * <p>只清统计/超时/图表等数据态与错误态，**不**动 scope —— scope 是用户偏好，
   * 归首页 store 管，由登出/会话失效时统一清除。epoch 递增会让在途响应全部作废。</p>
   */
  function reset(): void {
    epoch++
    inflightScopes.clear()
    summary.value = null
    loading.value = false
    error.value = null
  }

  return {
    scope,
    summary,
    loading,
    error,
    counts,
    timeoutTodos,
    timeoutCount,
    charts,
    bySystem,
    byProcess,
    trend7d,
    timeoutByNode,
    canViewAll,
    load,
    setScope,
    reset
  }
}
