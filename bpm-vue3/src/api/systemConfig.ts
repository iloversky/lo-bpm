import { del, get, post, put } from '@/utils/request'

/** 四期 Q-19~Q-25 系统配置中心 API 封装 */

// ---------------- Q-19 业务系统与凭证 ----------------
export function listSystemCategories(): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/system-categories')
}
export function createSystemCategory(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/system-categories', body)
}
export function updateSystemCategory(id: string, body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return put<Record<string, unknown>>(`/api/admin/system-categories/${encodeURIComponent(id)}`, body)
}
export function deleteSystemCategory(id: string): Promise<boolean> {
  return del<boolean>(`/api/admin/system-categories/${encodeURIComponent(id)}`)
}
export function getSystemGrants(systemCode: string): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>(`/api/admin/systems/${encodeURIComponent(systemCode)}/grants`)
}
export function saveSystemGrants(systemCode: string, body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return put<Record<string, unknown>>(`/api/admin/systems/${encodeURIComponent(systemCode)}/grants`, body)
}
export function listProcessTemplateOptions(): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/resource-options/process-templates')
}
export function listAdminSystems(): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/systems')
}
export function registerAdminSystem(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/systems', body)
}
export function updateAdminSystem(systemCode: string, body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return put<Record<string, unknown>>(`/api/admin/systems/${encodeURIComponent(systemCode)}`, body)
}
export function rotateAppSecret(systemCode: string): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>(`/api/admin/systems/${encodeURIComponent(systemCode)}/app-secret/rotate`)
}
export function listAdminTokens(systemCode: string): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>(`/api/admin/systems/${encodeURIComponent(systemCode)}/tokens`)
}
export function issueAdminToken(systemCode: string, body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>(`/api/admin/systems/${encodeURIComponent(systemCode)}/tokens`, body)
}
export function rotateAdminToken(tokenId: string): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>(`/api/admin/tokens/${encodeURIComponent(tokenId)}/rotate`)
}
export function revokeAdminToken(tokenId: string): Promise<boolean> {
  return post<boolean>(`/api/admin/tokens/${encodeURIComponent(tokenId)}/revoke`)
}

// ---------------- Q-20 配置中心 ----------------
export function listConfigKeys(): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/config-center/keys')
}
export function listConfigItems(params: Record<string, unknown>): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/config-center/items', params)
}
export function saveConfigItem(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/config-center/items', body)
}
export function deleteConfigItem(id: string): Promise<boolean> {
  return del<boolean>(`/api/admin/config-center/items/${encodeURIComponent(id)}`)
}
export function rollbackConfigItem(id: string, auditId?: string): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>(`/api/admin/config-center/items/${encodeURIComponent(id)}/rollback`, { auditId })
}
export function resolveConfig(params: Record<string, unknown>): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/config-center/resolve', params)
}
export function refreshConfigCache(): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/config-center/cache/refresh')
}
export function listConfigAudit(params: Record<string, unknown>): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/config-center/audit', params)
}

// ---------------- Q-21 待办通知 ----------------
export function listNotifyTemplates(systemCode?: string): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/notify-config/templates', { systemCode })
}
export function saveNotifyTemplate(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/notify-config/templates', body)
}
export function listNotifyChannels(): Promise<string[]> {
  return get<string[]>('/api/admin/notify-config/channels')
}
export function getNotifyChannelSettings(): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/notify-config/channel-settings')
}
export function saveNotifyChannelSettings(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return put<Record<string, unknown>>('/api/admin/notify-config/channel-settings', body)
}
export function getNotifyPolicy(params: Record<string, unknown>): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/notify-config/policy', params)
}
export function saveNotifyPolicy(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/notify-config/policy', body)
}
export function listNotifyPolicies(params: Record<string, unknown> = {}): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/notify-config/policies', params)
}
export function deleteNotifyPolicy(scopeType: string, scopeKey: string): Promise<boolean> {
  return del<boolean>(`/api/admin/notify-config/policies/${encodeURIComponent(scopeType)}/${encodeURIComponent(scopeKey)}`)
}
export function testSendNotify(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/notify-config/test-send', body)
}
export function listNotifyLogs(params: Record<string, unknown>): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/notify-config/logs', params)
}
export function retryNotifyLog(id: string): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>(`/api/admin/notify-config/logs/${encodeURIComponent(id)}/retry`)
}

// ---------------- Q-22 超时配置与工作日历 ----------------
export function listTimeoutPolicies(params: Record<string, unknown> = {}): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/timeout-config/policies', params)
}
export function getTimeoutPolicy(params: Record<string, unknown>): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/timeout-config/policy', params)
}
export function saveTimeoutPolicy(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/timeout-config/policy', body)
}
export function deleteTimeoutPolicy(scopeType: string, scopeKey: string): Promise<boolean> {
  return del<boolean>('/api/admin/timeout-config/policy', { params: { scopeType, scopeKey } })
}
export function listTimeoutProcessNodes(processKey: string): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/timeout-config/process-nodes', { processKey })
}
export function saveWorkCalendar(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/timeout/calendars', body)
}
export function ensureDefaultCalendar(): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/timeout-config/default-calendar/ensure')
}
export function getCalendarConfig(params: Record<string, unknown>): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/timeout-config/calendar-config', params)
}
export function saveHolidaySource(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/timeout-config/holiday-source', body)
}
export function syncHolidays(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/timeout-config/holiday-sync', body)
}

// ---------------- Q-23 统一待办 ----------------
export function getTodoConfig(params: Record<string, unknown>): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/todo-integration/config', params)
}
export function saveTodoConfig(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/todo-integration/config', body)
}
export function testPushTodo(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/todo-integration/test-push', body)
}
export function dispatchTodo(): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/todo-integration/dispatch')
}
export function listTodoEvents(params: Record<string, unknown>): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/todo-integration/events', params)
}
export function getTodoMonitor(params: Record<string, unknown>): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/todo-integration/monitor', params)
}

// ---------------- Q-24 外部人员接口 ----------------
export function listIdentityCatalog(): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/identity/interfaces/catalog')
}
export function listIdentityInterfaces(params: Record<string, unknown>): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/identity/interfaces', params)
}
export function saveIdentityInterface(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/identity/interfaces', body)
}
export function testIdentityInterface(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/identity/interfaces/test', body)
}
export function getEffectiveIdentityInterface(params: Record<string, unknown>): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/identity/interfaces/effective', params)
}
export function deleteIdentityInterface(id: string): Promise<boolean> {
  return del<boolean>(`/api/admin/identity/interfaces/${encodeURIComponent(id)}`)
}

// ---------------- Q-25 代理配置 ----------------
export function getAgentConfig(params: Record<string, unknown>): Promise<Record<string, unknown>> {
  return get<Record<string, unknown>>('/api/admin/agent-config', params)
}
export function saveAgentConfig(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/agent-config', body)
}
export function testAgentConfig(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/agent-config/test', body)
}
export function queryAgent(body: Record<string, unknown>): Promise<Record<string, unknown>> {
  return post<Record<string, unknown>>('/api/admin/agent-config/query', body)
}
export function listAgentAudit(params: Record<string, unknown>): Promise<Record<string, unknown>[]> {
  return get<Record<string, unknown>[]>('/api/admin/agent-config/audit', params)
}