import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import type { HomeScope } from '@/api/home'

/**
 * 首页全局视图开关状态（U-21）。
 *
 * <p>「查看全局超时待办（仅管理员可见）」属于用户偏好而非页面状态：
 * 首页组件卸载后若丢失，用户每次返回首页都要重新打开。因此这里用 Pinia 单例
 * 承载 scope —— Pinia 实例生命周期与应用一致，路由切换时组件销毁重建不会丢；
 * 同时写入 localStorage，浏览器刷新后仍能恢复。</p>
 *
 * <p>安全边界：持久化的只是「想看全局视图」这一偏好，真正能否看到由后端
 * {@code GET /api/home/summary} 的管理员白名单判定。账号切换或权限被收回时，
 * 前端会在收到越权响应后自动降级回「仅本人」并清除偏好（见 useHomeSummary）。</p>
 */

/** localStorage 键：首页全局视图开关状态 */
export const HOME_SCOPE_STORAGE_KEY = 'activiti.home.scope'

/** 读取持久化的范围；存储不可用或值非法时回退为「仅本人」 */
export function readPersistedHomeScope(): HomeScope {
  try {
    return localStorage.getItem(HOME_SCOPE_STORAGE_KEY) === 'all' ? 'all' : 'mine'
  } catch {
    /* 隐私模式/禁用存储：按「仅本人」处理 */
    return 'mine'
  }
}

/** 写入持久化的范围；存储不可用时静默降级（仅影响刷新后的保持） */
export function writePersistedHomeScope(scope: HomeScope): void {
  try {
    localStorage.setItem(HOME_SCOPE_STORAGE_KEY, scope)
  } catch {
    /* 隐私模式/禁用存储：忽略 */
  }
}

/** 清除持久化的范围 */
export function clearPersistedHomeScope(): void {
  try {
    localStorage.removeItem(HOME_SCOPE_STORAGE_KEY)
  } catch {
    /* 忽略 */
  }
}

/**
 * 首页视图状态 store。
 *
 * <p>只承载「全局视图开关」这一项用户偏好；统计、超时列表、图表等数据仍属
 * 页面级状态，由组件在进入首页时按当前 scope 重新拉取，保证数据新鲜。</p>
 */
export const useHomeStore = defineStore('home', () => {
  /** 当前查看范围：mine=仅本人，all=全局（仅管理员） */
  const scope = ref<HomeScope>(readPersistedHomeScope())

  /** 是否处于全局视图 */
  const isAll = computed(() => scope.value === 'all')

  /** 切换范围并持久化 */
  function setScope(next: HomeScope): void {
    scope.value = next
    writePersistedHomeScope(next)
  }

  /** 清除范围偏好，回到「仅本人」（登出/会话失效时调用，避免偏好串到下一个账号） */
  function clearScope(): void {
    scope.value = 'mine'
    clearPersistedHomeScope()
  }

  return {
    scope,
    isAll,
    setScope,
    clearScope
  }
})
