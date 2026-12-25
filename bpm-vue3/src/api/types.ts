/**
 * 统一响应结构，与后端 bpm-api 的 Result<T> 契约保持一致。
 * code = 0 表示成功；非 0 为错误码，message 为可直接展示的中文提示。
 */
export interface Result<T> {
  code: number
  data: T
  message: string
}

/** 成功响应码 */
export const RESULT_SUCCESS_CODE = 0

/**
 * 登录用户展示信息。
 * 后端仅在 HttpSession 中保存 loginUser，没有返回用户详情的 JSON 接口；
 * 前端只缓存登录框输入的 username 用于展示，不缓存任何凭证。
 */
export interface LoginUser {
  username: string
}

/** 登录结果：由 fetch 跟随重定向后的最终 URL 判定 */
export interface LoginResult {
  success: boolean
  message: string
}

/**
 * 统一分页结果，对应后端 com.cxt.api.common.PageResult<T>。
 * 两个 JSON 列表接口共用此结构。
 */
export interface PageResult<T> {
  list: T[]
  total: number
  pageNum: number
  pageSize: number
}

/**
 * 系统别字典项，对应后端 com.cxt.entity.SystemType（T-09 GET /api/systems）。
 * 后端三个字段均为 String，id 为十进制字符串（如 "1"）。
 */
export interface SystemItem {
  id: string
  sysName: string
  sysCode: string
}

/** 流程定义列表项，对应后端 com.cxt.vo.ModelVo（T-06 GET /api/models） */
export interface ModelItem {
  modelId: number
  systemId: number | null
  systemName: string | null
  modelName: string
  creUserName: string | null
  creTime: string | null
  /** 部署状态：'0'=未部署，'1'=已部署 */
  depStatus: string | null
  /** 运行中实例数（未部署/无运行中实例为 '0'） */
  instCount: string | null
  instId: string | null
  defId: string | null
  /** 模型格式标识：'bpmn2'=新版设计器，其它/null=旧设计器（三期 D-04 新增） */
  category?: string | null
}

/** 流程定义列表查询参数（T-06） */
export interface ModelListParams {
  systemId?: string
  modelName?: string
  /** 部署状态：'0'=未部署，'1'=已部署 */
  deployStatus?: string
  pageNum?: number
  pageSize?: number
}

/** 流程实例列表项，对应后端 com.cxt.entity.ProcInstance（T-06 GET /api/proc-insts） */
export interface ProcInstItem {
  procInstId: string
  systemName: string | null
  procName: string | null
  startUser: string | null
  /** 业务单号 */
  busKey: string | null
  submitUser: string | null
  startTime: string | null
  endTime: string | null
  /** 当前节点（已结束为"已结束"） */
  curNode: string | null
  /** 运行状态：'1'=运行中，'0'=已结束 */
  runStat: string | null
  modelId: string | null
  /** 实例所属模型格式标识：'bpmn2'=新版设计器，其它/null=经典版（P3 D-21 新增） */
  modelCategory?: string | null
}

/** 流程实例列表查询参数（T-06） */
export interface ProcInstListParams {
  systemId?: string
  procName?: string
  busKey?: string
  submitter?: string
  /** 运行状态：'1'=运行中，'0'=已结束 */
  status?: string
  pageNum?: number
  pageSize?: number
}

/**
 * 流程实例详情（T-25 现有 GET /api/v1/flow/process-instances/{procInstId} 返回的 data）。
 *
 * <p>后端旧接口只返回实例核心字段（不含 systemName/procName/modelId/runStat 等列表扩展字段），
 * 因此这些字段全部可选；页面展示时与列表行数据做兜底合并。</p>
 */
export interface ProcInstDetail {
  procInstId: string
  systemName?: string | null
  procName?: string | null
  startUser?: string | null
  busKey?: string | null
  submitUser?: string | null
  startTime?: string | null
  endTime?: string | null
  curNode?: string | null
  runStat?: string | null
  modelId?: string | null
  /** 实例所属模型格式标识：'bpmn2'=新版设计器，其它/null=经典版（用于追踪态分流） */
  modelCategory?: string | null
  /** 当前节点 ID（详情接口返回，可能多个以逗号分隔） */
  curNodeId?: string | null
  /** 当前处理人（详情接口返回） */
  currUser?: string | null
  procDefId?: string | null
  undoUsers?: string | null
  count?: string | null
}

/* ==================== 二期「任务管理」领域类型（U-02/U-03） ==================== */

/**
 * 任务接口统一归一化结果。
 *
 * <p>把统一流程接口 `/api/v1/flow/**` 的 `Result{code, data, message}` 收敛为同一结构：
 * `ok` 表示业务成功，`count` 为列表总数（分页接口放在顶层），`message` 为可直接展示的中文提示。</p>
 */
export interface TaskResult<T> {
  ok: boolean
  data: T | null
  count: number
  message: string
}

/** 任务流程变量：后端以 JSON 字符串接收，前端传对象，由适配层统一序列化 */
export type TaskVariables = Record<string, unknown>

/** 待办任务行：GET /api/v1/flow/tasks 返回的 data[] */
export interface TodoItem {
  taskId: string
  id?: string
  /** 当前处理人；代理时形如 "登录名,实际处理人"（后端拼接） */
  assignee?: string | null
  owner?: string | null
  /** 委派状态：Activiti DelegationState，PENDING=被委派待完成 */
  delegationState?: string | null
  nodeName?: string | null
  nodeId?: string | null
  procInstId?: string | null
  procDefId?: string | null
  procName?: string | null
  busKey?: string | null
  startUser?: string | null
  submitUser?: string | null
  submitTime?: string | null
  startTime?: string | null
  createTime?: string | null
}

/** 已办任务行：GET /api/v1/flow/tasks/approved 返回的 data[]，对齐后端 ApprovedVo */
export interface ApprovedItem {
  procDefId?: string | null
  procInstId: string
  busKey?: string | null
  currNodeId?: string | null
  currNodeName?: string | null
  startUser?: string | null
  currUser?: string | null
  createTime?: string | null
  startTime?: string | null
  endTime?: string | null
  submitUser?: string | null
}

/** 审批历史行：GET /api/v1/flow/process-instances/{procInstId}/history 返回的 data[]，对齐后端 HistoryMessage */
export interface HistoryItem {
  taskId?: string | null
  submitUser?: string | null
  submitDate?: string | null
  receiveDate?: string | null
  comments?: string | null
  nodeName?: string | null
  nodeId?: string | null
  /** 处理结果：0=通过 */
  pass?: string | null
  action?: string | null
}

/** 参与者信息：对齐后端 ParticipantVo（仅列前端展示与选人需要的字段） */
export interface ParticipantItem {
  username: string
  realname?: string | null
  orgNameFull?: string | null
  post?: string | null
}

/** 下一节点候选：GET /api/v1/flow/process-instances/next-node-candidates 返回的 data[] */
export interface NextNodeItem {
  nodeId: string
  nodeName: string
  nodeNameLabel?: string
  /** 排序值（越小越靠后） */
  order?: number
  /** 节点是否配置为多实例 */
  multi?: boolean
  /** 多实例执行方式：parallel=并行多实例，sequential=顺序多实例 */
  multiInstanceType?: 'parallel' | 'sequential' | null
  /** 多实例集合表达式，如 ${users} */
  collectionExpression?: string | null
  /** 从集合表达式提取的简单变量名，如 users */
  collectionVariable?: string | null
  /** 多实例元素变量，如 user */
  elementVariable?: string | null
  /** 多实例基数表达式或固定值 */
  cardinality?: string | number | null
  /** 节点办理人表达式 */
  assignee?: string | null
  /** 是否位于并行分支（网关） */
  parallel?: boolean
  formKey?: string | null
  nextUserInfo?: ParticipantItem[]
  [key: string]: unknown
}

/** 提交时按节点选择的处理人：多实例节点 users 可多个，普通节点仅 1 个 */
export interface NextNodeAssignment {
  nodeId: string
  users: string[]
}

/** 可退回节点：GET /api/v1/flow/tasks/{taskId}/previous-nodes 返回的 data[]，字段与审批历史一致 */
export type PreNodeItem = HistoryItem

/** 审批弹窗提交载荷：意见 + 可选的下一步处理人/目标节点 */
export interface ApprovalPayload {
  opinion: string
  nextUser?: string
  targetNodeId?: string
  /** 提交场景按下一节点分别指定的处理人（多实例可多人） */
  nextAssignments?: NextNodeAssignment[]
}

/** 详情抽屉字段定义 */
export interface DetailField {
  label: string
  key: string
}

/** 阅读记录行：/api/my/read-todo、/api/my/read-done 返回的分项，字段与阅读记录表对齐 */
export interface ReadItem {
  id: number | string
  title?: string | null
  /** 知会来源：USER/ROLE/STARTER/SUBMITTER/VAR（本期仅存储与透传，生成钩子后置） */
  ccType?: string | null
  ccValue?: string | null
  procInstId?: string | null
  taskId?: string | null
  nodeId?: string | null
  nodeName?: string | null
  busKey?: string | null
  sender?: string | null
  receiver?: string | null
  readFlag?: string | number | boolean | null
  createTime?: string | null
  readTime?: string | null
}

/** 我的发起列表项，对应 GET /api/my/started（字段对齐 ProcInstance / ProcInstItem） */
export interface StartedItem {
  procInstId: string
  systemName?: string | null
  procName?: string | null
  startUser?: string | null
  busKey?: string | null
  submitUser?: string | null
  startTime?: string | null
  endTime?: string | null
  /** 当前节点（已结束为“已结束”） */
  curNode?: string | null
  /** 当前处理人（运行中任务办理人，已结束为空） */
  currUser?: string | null
  /** 运行状态：'1'=运行中，'0'=已结束 */
  runStat?: string | null
  modelId?: string | null
}

/** 已部署流程定义选项，对应 GET /api/process-defs（key 直接作为 startProc 的 procDefId） */
export interface ProcessDefItem {
  key: string
  name?: string | null
  version?: number | string | null
  defId?: string | null
  modelId?: string | null
}

/* ==================== 首页工作台（U-18） ==================== */

/** 首页四个统计数字；待阅位在 U-15 前固定为 0 */
export interface HomeCounts {
  todo: number
  started: number
  approved: number
  readTodo: number
  /** 运行中实例数：我发起的、尚未结束的流程实例（U-20） */
  runningInstances: number
  /** 超时总数：与超时列表同口径，但不受 Top5 截断（U-20） */
  timeoutTotal: number
}

/** 超时待办：命中“超时配置”且超时任务已到期（bpm_task_timeout）的任务 */
export interface HomeTimeoutTodo {
  taskId: string
  procInstId: string
  procName?: string | null
  busKey?: string | null
  nodeName?: string | null
  assignee?: string | null
  systemName?: string | null
  createTime?: string | null
  dueDate?: string | null
  overdueHours: number
}

/** 图表通用数据项：系统分布用 todo/running/finished，其余用 count */
export interface HomeChartItem {
  name: string
  systemName?: string | null
  todo?: number
  running?: number
  finished?: number
  count?: number
}

/** 近 7 天趋势按日期分桶 */
export interface HomeTrendItem {
  date: string
  started: number
  finished: number
}

/** 图表序列：名称 + 与类目对齐的数值 */
export interface HomeChartSeries {
  name: string
  values: number[]
}

/** GET /api/home/summary 返回体 */
export interface HomeSummary {
  counts: HomeCounts
  timeoutTodos: HomeTimeoutTodo[]
  charts: {
    bySystem: HomeChartItem[]
    byProcess: HomeChartItem[]
    trend7d: HomeTrendItem[]
    timeoutByNode: HomeChartItem[]
  }
  canViewAll: boolean
  scope: 'mine' | 'all' | string
}

