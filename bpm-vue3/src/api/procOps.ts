import { get, post } from '@/utils/request'

/** 四期 Q-27~Q-30 管理员流程运维接口基础路径 */
export const PROC_OPS_BASE = '/api/admin/proc-ops'

export interface ProcOpsDefinition {
  id: string
  deploymentId: string
  key: string
  name: string | null
  version: number
}

export interface ProcOpsUserTask {
  id: string
  name: string | null
  multiInstance: boolean
}

export interface ProcOpsTask {
  id: string
  name: string | null
  taskDefinitionKey: string
  processInstanceId: string
  processDefinitionId: string
  assignee: string | null
  owner: string | null
  candidateUsers?: string[]
  candidateGroups?: string[]
}

export interface ProcOpsInstanceTasks {
  instance: {
    id: string
    processDefinitionId: string
    processDefinitionKey: string | null
    businessKey: string | null
    name: string | null
    ended: boolean
    suspended: boolean
  }
  tasks: ProcOpsTask[]
}

export interface ProcOpsUserTaskList {
  definition?: ProcOpsDefinition
  instanceId?: string
  processDefinitionId?: string
  userTasks: ProcOpsUserTask[]
}

export interface ProcOpsAuditItem {
  id: string
  operator: string
  procInstId: string | null
  procDefId: string | null
  taskId: string | null
  action: string
  target: string | null
  reason: string
  result: string
  errorMessage: string | null
  clientIp: string | null
  createdAt: string | null
}

export interface ProcOpsAuditQuery {
  procInstId?: string
  action?: string
  limit?: number
}

function enc(value: string): string {
  return encodeURIComponent(value)
}

export function listProcOpsDefinitions(): Promise<ProcOpsDefinition[]> {
  return get<ProcOpsDefinition[]>(`${PROC_OPS_BASE}/definitions`)
}

export function listProcOpsUserTasks(procDefKey: string): Promise<ProcOpsUserTaskList> {
  return get<ProcOpsUserTaskList>(`${PROC_OPS_BASE}/definitions/${enc(procDefKey)}/user-tasks`)
}

export function listProcOpsInstanceUserTasks(procInstId: string): Promise<ProcOpsUserTaskList> {
  return get<ProcOpsUserTaskList>(`${PROC_OPS_BASE}/instances/${enc(procInstId)}/user-tasks`)
}

export function listProcOpsActiveTasks(procInstId: string): Promise<ProcOpsInstanceTasks> {
  return get<ProcOpsInstanceTasks>(`${PROC_OPS_BASE}/instances/${enc(procInstId)}/tasks`)
}

export function terminateProcInst(procInstId: string, reason: string): Promise<{ ended: boolean }> {
  return post<{ ended: boolean }>(`${PROC_OPS_BASE}/instances/${enc(procInstId)}/terminate`, { reason })
}

export function reassignProcTask(
  procInstId: string,
  taskId: string,
  body: { assignee: string; reason: string }
): Promise<{ procInstId: string; taskId: string; assignee: string }> {
  return post(`${PROC_OPS_BASE}/instances/${enc(procInstId)}/tasks/${enc(taskId)}/reassign`, body)
}

export function jumpProcInst(
  procInstId: string,
  body: { targetActivityId: string; assignee: string; reason: string }
): Promise<{ procInstId: string; targetActivityId: string; assignee: string; taskIds: string[] }> {
  return post(`${PROC_OPS_BASE}/instances/${enc(procInstId)}/jump`, body)
}

export function startProcAt(body: {
  procDefKey: string
  activityId: string
  assignee: string
  businessKey?: string
  reason: string
}): Promise<{ procInstId: string; procDefId: string; activityId: string; assignee: string }> {
  return post(`${PROC_OPS_BASE}/instances/start-at`, body)
}

export function listProcOpsAudit(params: ProcOpsAuditQuery = {}): Promise<ProcOpsAuditItem[]> {
  return get<ProcOpsAuditItem[]>(`${PROC_OPS_BASE}/audit`, params)
}