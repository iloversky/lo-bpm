<script setup lang="ts">
import { computed, h, onMounted, ref, watch } from 'vue'
import {
  NButton,
  NCard,
  NCheckbox,
  NDataTable,
  NDescriptions,
  NDescriptionsItem,
  NInput,
  NModal,
  NPagination,
  NSelect,
  NSpace,
  useMessage,
  type DataTableColumns,
  type SelectOption
} from 'naive-ui'
import { useDictStore } from '@/stores/dict'
import { showError } from '@/utils/feedback'
import type { ProcInstItem } from '@/api/types'
import { useProcInstList } from '@/composables/useProcInstList'
import { buildProcInstDetailView, useProcInstDetail } from '@/composables/useProcInstDetail'
import { useProcInstTrace } from '@/composables/useProcInstTrace'
import { useProcOps } from '@/composables/useProcOps'

/**
 * 流程实例管理页（T-24 列表 + T-25 详情/轨迹跳转，替代旧页 procInstManage.html）。
 *
 * <p>列表数据来自 GET /api/proc-insts（JSON 分页）；详情来自存量
 * GET /api/v1/flow/process-instances/{procInstId}；轨迹直接跳设计器三态路由
 * `/designer?mode=trace&modelId=xxx&procInstId=yyy`（iframe 指向 showInstModeler.html）。</p>
 */
const dict = useDictStore()
const message = useMessage()
const { query, list, total, loading, load, search, reset, setPage, setPageSize } =
  useProcInstList()
const {
  visible: detailVisible,
  loading: detailLoading,
  target: detailTarget,
  detail: detailData,
  open: openDetail,
  close: closeDetail
} = useProcInstDetail()
const { viewTrace } = useProcInstTrace()

/**
 * 四期 Q-27~Q-30：管理员流程运维（终止 / 活动任务改派 / 节点跳转 / 按节点启动 / 审计）。
 * 所有变更操作成功后刷新实例列表，保证页面状态与后端一致。
 */
const {
  submitting: opsSubmitting,
  terminateVisible,
  terminateTarget,
  terminateReason,
  terminateConfirm,
  openTerminate,
  submitTerminate,
  tasksVisible,
  tasksLoading,
  activeTasks,
  openTasks,
  loadTasks,
  reassignVisible,
  reassignTarget,
  reassignAssignee,
  reassignReason,
  openReassign,
  submitReassign,
  jumpVisible,
  jumpInstId,
  jumpNodesLoading,
  jumpTargetActivityId,
  jumpAssignee,
  jumpReason,
  jumpConfirm,
  jumpSelectableNodes,
  jumpMultiCount,
  openJump,
  submitJump,
  startVisible,
  startDefinitions,
  startProcDefKey,
  startSelectableNodes,
  startMultiCount,
  startActivityId,
  startAssignee,
  startBusinessKey,
  startReason,
  startConfirm,
  openStart,
  handleStartProcDefChange,
  submitStart,
  auditVisible,
  auditLoading,
  auditRows,
  auditScope,
  openAudit,
  loadAudit
} = useProcOps(message, load)

const canOpsSelected = computed(
  () => !!selectedInst.value && selectedInst.value.runStat === '1'
)
const jumpNodeOptions = computed<SelectOption[]>(() =>
  jumpSelectableNodes.value.map((node) => ({
    label: `${node.name || node.id}（${node.id}）`,
    value: node.id
  }))
)
const startNodeOptions = computed<SelectOption[]>(() =>
  startSelectableNodes.value.map((node) => ({
    label: `${node.name || node.id}（${node.id}）`,
    value: node.id
  }))
)
const startProcDefOptions = computed<SelectOption[]>(() =>
  startDefinitions.value.map((def) => ({
    label: `${def.name || def.key}（${def.key}，v${def.version}）`,
    value: def.key
  }))
)
const auditTitle = computed(() =>
  auditScope.value ? `运维审计（实例 ${auditScope.value}）` : '运维审计（最近 50 条）'
)
const AUDIT_ACTION_LABELS: Record<string, string> = {
  TERMINATE: '终止实例',
  REASSIGN: '任务改派',
  JUMP: '节点跳转',
  START_AT: '按节点启动'
}

function auditActionLabel(action: string): string {
  return AUDIT_ACTION_LABELS[action] ?? action
}

function requireSelectedInst(): ProcInstItem | null {
  const row = selectedInst.value
  if (!row) {
    message.warning('请选择一条记录')
    return null
  }
  return row
}

function handleTerminate(): void {
  const row = requireSelectedInst()
  if (!row) return
  if (row.runStat !== '1') {
    message.warning('仅运行中的流程实例可终止')
    return
  }
  openTerminate(row)
}

async function handleTasks(): Promise<void> {
  const row = requireSelectedInst()
  if (!row) return
  if (row.runStat !== '1') {
    message.warning('仅运行中的流程实例可查看活动任务')
    return
  }
  await openTasks(row)
}

async function handleJump(): Promise<void> {
  const row = requireSelectedInst()
  if (!row) return
  if (row.runStat !== '1') {
    message.warning('仅运行中的流程实例可执行节点跳转')
    return
  }
  await openJump(row)
}

function handleAudit(): void {
  void openAudit(selectedInst.value ?? undefined)
}

/**
 * 选中实例号：旧页面复选框本就支持多选，但查看仅允许“恰好一条”，
 * 由 selectedInst 只在单选时返回行统一约束（与定义列表 T-16 起做法一致）。
 */
const selectedIds = ref<string[]>([])
const selectedInst = computed<ProcInstItem | null>(() =>
  selectedIds.value.length === 1
    ? (list.value.find((row) => row.procInstId === selectedIds.value[0]) ?? null)
    : null
)

// 列表刷新/筛选后剔除已不在当前页的选中行，避免操作来源于过期行
watch(list, (rows) => {
  if (selectedIds.value.length === 0) return
  const validIds = new Set(rows.map((row) => row.procInstId))
  selectedIds.value = selectedIds.value.filter((id) => validIds.has(id))
})

/** 查询区系统别下拉：字典选项前加“全部”项（value 为空串代表不筛选） */
const systemOptions = computed<SelectOption[]>(() => [
  { label: '全部', value: '' },
  ...dict.options.map((item) => ({ label: item.label, value: item.value }))
])

/** 运行状态下拉：对齐旧页面 procInstManage.html 的 runStat */
const runStatusOptions = [
  { label: '全部', value: '' },
  { label: '运行中', value: '1' },
  { label: '已结束', value: '0' }
]

/** 每页条数选项 */
const pageSizeOptions = [5, 10, 20, 50]

/** 时间截断到秒（列表接口可能带毫秒），空值显示 '-'（对齐旧页 substring(0,19)） */
function formatTime(value: string | null | undefined): string {
  const text = (value ?? '').trim()
  return text ? text.slice(0, 19) : '-'
}

/** 表格列：业务字段与顺序对齐旧页面 procInstManage.html，首列为单操作约束用的选择列 */
const columns: DataTableColumns<ProcInstItem> = [
  {
    title: '选择',
    key: 'select',
    width: 64,
    render: (row) =>
      h(NCheckbox, {
        checked: selectedIds.value.includes(row.procInstId),
        'onUpdate:checked': (checked: boolean) => {
          selectedIds.value = checked
            ? [...selectedIds.value, row.procInstId]
            : selectedIds.value.filter((id) => id !== row.procInstId)
        }
      })
  },
  { title: '流程实例号', key: 'procInstId', width: 110, ellipsis: { tooltip: true }, render: (row) => row.procInstId },
  { title: '系统别', key: 'systemName', width: 110, ellipsis: { tooltip: true }, render: (row) => row.systemName ?? '-' },
  { title: '流程名称', key: 'procName', width: 170, ellipsis: { tooltip: true }, render: (row) => row.procName ?? '-' },
  { title: '流程开启人', key: 'startUser', width: 120, ellipsis: { tooltip: true }, render: (row) => row.startUser ?? '-' },
  { title: '业务单据号', key: 'busKey', width: 150, ellipsis: { tooltip: true }, render: (row) => row.busKey ?? '-' },
  { title: '提交人', key: 'submitUser', width: 120, ellipsis: { tooltip: true }, render: (row) => row.submitUser ?? '-' },
  { title: '开始时间', key: 'startTime', width: 165, ellipsis: { tooltip: true }, render: (row) => formatTime(row.startTime) },
  { title: '结束时间', key: 'endTime', width: 165, ellipsis: { tooltip: true }, render: (row) => formatTime(row.endTime) },
  { title: '当前节点', key: 'curNode', width: 150, ellipsis: { tooltip: true }, render: (row) => row.curNode ?? '-' }
]

/** 详情展示字段：详情接口优先，缺失字段回退列表行（旧详情 SQL 不返回系统别/流程名/runStat） */
const detailView = computed(() => buildProcInstDetailView(detailTarget.value, detailData.value))

/** 查看详情：未选中提示；请求失败由请求层统一提示，这里同步给出兜底提示 */
async function handleDetail(): Promise<void> {
  const row = selectedInst.value
  if (!row) {
    message.warning('请选择一条记录')
    return
  }
  try {
    await openDetail(row)
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '查看详情失败')
  }
}

/** 查看流程轨迹：未选中提示；缺少模型 ID 等本地校验错误给出中文提示 */
function handleTrace(): void {
  const row = selectedInst.value
  if (!row) {
    message.warning('请选择一条记录')
    return
  }
  try {
    viewTrace(row)
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '查看流程轨迹失败')
  }
}

onMounted(() => {
  void load()
  void dict.ensureLoaded()
})

defineExpose({
  load,
  search,
  reset,
  setPage,
  setPageSize,
  query,
  handleDetail,
  handleTrace,
  closeDetail
})
</script>

<template>
  <n-card title="流程实例">
    <n-space vertical :size="16">
      <!-- 查询区：系统别 / 流程名称 / 业务单号 / 提交人 / 运行状态，对齐旧页面筛选条件 -->
      <n-space align="center" :size="12">
        <n-select
          v-model:value="query.systemId"
          :options="systemOptions"
          placeholder="系统别"
          clearable
          style="width: 160px"
        />
        <n-input
          v-model:value="query.procName"
          placeholder="流程名称"
          clearable
          style="width: 180px"
        />
        <n-input
          v-model:value="query.busKey"
          placeholder="业务单号"
          clearable
          style="width: 180px"
        />
        <n-input
          v-model:value="query.submitter"
          placeholder="提交人"
          clearable
          style="width: 150px"
        />
        <n-select
          v-model:value="query.status"
          :options="runStatusOptions"
          placeholder="运行状态"
          clearable
          style="width: 140px"
        />
        <n-button type="primary" :loading="loading" @click="search">查询</n-button>
        <n-button @click="reset">重置</n-button>
        <n-button type="primary" :disabled="!selectedInst" @click="handleDetail">
          查看详情
        </n-button>
        <n-button type="primary" :disabled="!selectedInst" @click="handleTrace">
          查看流程轨迹
        </n-button>
      </n-space>

      <!-- 管理员流程运维区：终止 / 活动任务改派 / 节点跳转 / 按节点启动 / 运维审计 -->
      <n-space align="center" :size="12" class="ops-toolbar">
        <span class="ops-toolbar-label">管理员运维：</span>
        <n-button type="error" :disabled="!canOpsSelected" @click="handleTerminate">
          终止实例
        </n-button>
        <n-button type="primary" :disabled="!canOpsSelected" @click="handleTasks">
          活动任务 / 改派
        </n-button>
        <n-button type="primary" :disabled="!canOpsSelected" @click="handleJump">
          节点跳转
        </n-button>
        <n-button type="primary" @click="openStart">按节点启动</n-button>
        <n-button @click="handleAudit">运维审计</n-button>
      </n-space>

      <!-- 列表区：数据来自 /api/proc-insts JSON 接口，不解析 HTML -->
      <n-data-table
        :columns="columns"
        :data="list"
        :loading="loading"
        :bordered="false"
        :single-line="false"
        :scroll-x="1320"
        :row-key="(row: ProcInstItem) => row.procInstId"
      />

      <!-- 分页区：默认每页 10 条，与后端 PageParam 默认值一致 -->
      <n-space justify="end">
        <n-pagination
          :page="query.pageNum"
          :page-size="query.pageSize"
          :item-count="total"
          :page-sizes="pageSizeOptions"
          show-size-picker
          @update:page="setPage"
          @update:page-size="setPageSize"
        />
      </n-space>
    </n-space>

    <!-- 详情弹层：展示流程实例关键字段（业务单号、当前节点、状态、提交人、时间等） -->
    <n-modal
      v-model:show="detailVisible"
      preset="card"
      title="流程实例详情"
      style="width: 680px"
      :mask-closable="false"
    >
      <div v-if="detailLoading" class="detail-loading">加载中...</div>
      <n-descriptions v-else bordered :column="2" size="small" label-placement="left">
        <n-descriptions-item label="流程实例号">
          {{ detailView.procInstId }}
        </n-descriptions-item>
        <n-descriptions-item label="运行状态">
          {{ detailView.status }}
        </n-descriptions-item>
        <n-descriptions-item label="系统别">
          {{ detailView.systemName }}
        </n-descriptions-item>
        <n-descriptions-item label="流程名称">
          {{ detailView.procName }}
        </n-descriptions-item>
        <n-descriptions-item label="业务单号">
          {{ detailView.busKey }}
        </n-descriptions-item>
        <n-descriptions-item label="当前节点">
          {{ detailView.curNode }}
        </n-descriptions-item>
        <n-descriptions-item label="提交人">
          {{ detailView.submitUser }}
        </n-descriptions-item>
        <n-descriptions-item label="流程开启人">
          {{ detailView.startUser }}
        </n-descriptions-item>
        <n-descriptions-item label="开始时间">
          {{ detailView.startTime }}
        </n-descriptions-item>
        <n-descriptions-item label="结束时间">
          {{ detailView.endTime }}
        </n-descriptions-item>
      </n-descriptions>
      <template #footer>
        <n-space justify="end">
          <n-button @click="closeDetail">关闭</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- Q-28 终止流程实例：原因必填 + 危险操作二次确认 -->
    <n-modal
      v-model:show="terminateVisible"
      preset="card"
      title="终止流程实例"
      style="width: 560px"
      :mask-closable="false"
    >
      <n-space vertical :size="12">
        <div class="ops-warning">
          即将终止流程实例 <b>{{ terminateTarget?.procInstId }}</b>
          （{{ terminateTarget?.procName || '-' }}）。终止后实例立即结束且不可恢复。
        </div>
        <div class="ops-field-label">操作原因（必填）</div>
        <n-input
          v-model:value="terminateReason"
          type="textarea"
          placeholder="请输入终止原因"
          :autosize="{ minRows: 3, maxRows: 5 }"
        />
        <n-checkbox v-model:checked="terminateConfirm">
          我确认终止该流程实例，此操作不可恢复
        </n-checkbox>
      </n-space>
      <template #footer>
        <n-space justify="end">
          <n-button @click="terminateVisible = false">取消</n-button>
          <n-button type="error" :loading="opsSubmitting" @click="submitTerminate">
            确认终止
          </n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- Q-29 活动任务列表：按 taskId 精准展示并行/多实例任务 -->
    <n-modal
      v-model:show="tasksVisible"
      preset="card"
      title="活动任务与改派"
      style="width: 820px"
      :mask-closable="false"
    >
      <div v-if="tasksLoading" class="detail-loading">加载中...</div>
      <div v-else-if="activeTasks.length === 0" class="ops-empty">当前没有活动任务</div>
      <div v-else class="ops-task-list">
        <div v-for="task in activeTasks" :key="task.id" class="ops-task-row">
          <div class="ops-task-info">
            <div class="ops-task-name">
              {{ task.name || task.taskDefinitionKey }}（{{ task.taskDefinitionKey }}）
            </div>
            <div class="ops-task-meta">任务 ID：{{ task.id }}</div>
            <div class="ops-task-meta">
              当前办理人：{{ task.assignee || '未认领' }}；候选组：{{
                (task.candidateGroups || []).join('、') || '-'
              }}；候选人：{{ (task.candidateUsers || []).join('、') || '-' }}
            </div>
          </div>
          <n-button type="primary" @click="openReassign(task)">改派</n-button>
        </div>
      </div>
      <template #footer>
        <n-space justify="end">
          <n-button @click="loadTasks">刷新</n-button>
          <n-button @click="tasksVisible = false">关闭</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- Q-29 改派任务办理人 -->
    <n-modal
      v-model:show="reassignVisible"
      preset="card"
      title="改派任务办理人"
      style="width: 560px"
      :mask-closable="false"
    >
      <n-space vertical :size="12">
        <div class="ops-summary">
          任务：{{ reassignTarget?.name || reassignTarget?.taskDefinitionKey }}（{{
            reassignTarget?.id
          }}）；当前办理人：{{ reassignTarget?.assignee || '未认领' }}
        </div>
        <div class="ops-field-label">目标办理人账号（必填）</div>
        <n-input v-model:value="reassignAssignee" placeholder="请输入有效用户账号，如 ZHANGSAN" />
        <div class="ops-field-label">操作原因（必填）</div>
        <n-input
          v-model:value="reassignReason"
          type="textarea"
          placeholder="请输入改派原因"
          :autosize="{ minRows: 3, maxRows: 5 }"
        />
      </n-space>
      <template #footer>
        <n-space justify="end">
          <n-button @click="reassignVisible = false">取消</n-button>
          <n-button type="primary" :loading="opsSubmitting" @click="submitReassign">
            确认改派
          </n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- Q-30 节点跳转：目标节点取自当前实例部署的 BPMN 用户任务 -->
    <n-modal
      v-model:show="jumpVisible"
      preset="card"
      title="节点跳转"
      style="width: 620px"
      :mask-closable="false"
    >
      <n-space vertical :size="12">
        <div class="ops-warning">
          将把流程实例 <b>{{ jumpInstId }}</b> 的全部当前活动节点跳转到目标用户任务节点，
          原活动待办将被取消，此操作不可自动撤销。
        </div>
        <div class="ops-field-label">目标节点（必填）</div>
        <div v-if="jumpNodesLoading" class="ops-hint">节点加载中...</div>
        <n-select
          v-else
          v-model:value="jumpTargetActivityId"
          :options="jumpNodeOptions"
          placeholder="请选择目标用户任务节点"
        />
        <div v-if="jumpMultiCount > 0" class="ops-hint">
          已过滤 {{ jumpMultiCount }} 个多实例会签节点：多实例节点暂不支持直接跳转，可改用改派、退回或终止。
        </div>
        <div class="ops-field-label">目标办理人账号（必填）</div>
        <n-input v-model:value="jumpAssignee" placeholder="请输入有效用户账号，如 LISI" />
        <div class="ops-field-label">操作原因（必填）</div>
        <n-input
          v-model:value="jumpReason"
          type="textarea"
          placeholder="请输入跳转原因"
          :autosize="{ minRows: 3, maxRows: 5 }"
        />
        <n-checkbox v-model:checked="jumpConfirm">
          我确认执行节点跳转，原活动任务将被取消
        </n-checkbox>
      </n-space>
      <template #footer>
        <n-space justify="end">
          <n-button @click="jumpVisible = false">取消</n-button>
          <n-button type="primary" :loading="opsSubmitting" @click="submitJump">
            确认跳转
          </n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- Q-30 按节点启动：从流程定义任意用户任务节点直接启动新实例 -->
    <n-modal
      v-model:show="startVisible"
      preset="card"
      title="按节点启动流程"
      style="width: 620px"
      :mask-closable="false"
    >
      <n-space vertical :size="12">
        <div class="ops-warning">
          将跳过目标节点之前的全部节点，直接从所选用户任务节点启动新流程实例；并行分支内节点不支持单独启动。
        </div>
        <div class="ops-field-label">流程定义（必填）</div>
        <n-select
          v-model:value="startProcDefKey"
          :options="startProcDefOptions"
          placeholder="请选择流程定义"
          @update:value="handleStartProcDefChange"
        />
        <div class="ops-field-label">启动节点（必填）</div>
        <n-select
          v-model:value="startActivityId"
          :options="startNodeOptions"
          :disabled="!startProcDefKey"
          placeholder="请先选择流程定义"
        />
        <div v-if="startMultiCount > 0" class="ops-hint">
          已过滤 {{ startMultiCount }} 个多实例会签节点：多实例节点暂不支持直接按节点启动。
        </div>
        <div class="ops-field-label">目标办理人账号（必填）</div>
        <n-input v-model:value="startAssignee" placeholder="请输入有效用户账号，如 ZHANGSAN" />
        <div class="ops-field-label">业务单据号（可选）</div>
        <n-input v-model:value="startBusinessKey" placeholder="请输入业务单据号" />
        <div class="ops-field-label">操作原因（必填）</div>
        <n-input
          v-model:value="startReason"
          type="textarea"
          placeholder="请输入按节点启动原因"
          :autosize="{ minRows: 3, maxRows: 5 }"
        />
        <n-checkbox v-model:checked="startConfirm">
          我确认跳过前置节点直接启动流程实例
        </n-checkbox>
      </n-space>
      <template #footer>
        <n-space justify="end">
          <n-button @click="startVisible = false">取消</n-button>
          <n-button type="primary" :loading="opsSubmitting" @click="submitStart">
            确认启动
          </n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- Q-27 运维审计：记录每次管理员操作的成功与失败 -->
    <n-modal
      v-model:show="auditVisible"
      preset="card"
      :title="auditTitle"
      style="width: 960px"
      :mask-closable="false"
    >
      <div v-if="auditLoading" class="detail-loading">加载中...</div>
      <div v-else-if="auditRows.length === 0" class="ops-empty">暂无运维审计记录</div>
      <div v-else class="ops-audit-wrap">
        <table class="ops-audit-table">
          <thead>
            <tr>
              <th>时间</th>
              <th>操作人</th>
              <th>动作</th>
              <th>目标</th>
              <th>结果</th>
              <th>原因</th>
              <th>错误信息</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in auditRows" :key="item.id">
              <td>{{ formatTime(item.createdAt) }}</td>
              <td>{{ item.operator }}</td>
              <td>{{ auditActionLabel(item.action) }}</td>
              <td>{{ item.target || '-' }}</td>
              <td :class="item.result === 'SUCCESS' ? 'ops-ok' : 'ops-fail'">
                {{ item.result === 'SUCCESS' ? '成功' : '失败' }}
              </td>
              <td>{{ item.reason }}</td>
              <td>{{ item.errorMessage || '-' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <template #footer>
        <n-space justify="end">
          <n-button @click="loadAudit">刷新</n-button>
          <n-button @click="auditVisible = false">关闭</n-button>
        </n-space>
      </template>
    </n-modal>
  </n-card>
</template>

<style scoped>
.detail-loading {
  padding: 24px 0;
  text-align: center;
  color: var(--app-text-sub);
}

.ops-toolbar-label {
  color: var(--app-text-sub);
  font-weight: 600;
}

.ops-warning {
  padding: 10px 12px;
  border-radius: 6px;
  border: 1px solid #f0b4a8;
  background: #fff7f5;
  color: #a4321b;
  line-height: 1.6;
}

.ops-summary {
  color: var(--app-text);
  line-height: 1.6;
}

.ops-field-label {
  color: var(--app-text);
  font-weight: 600;
}

.ops-hint {
  color: var(--app-text-sub);
  font-size: 12px;
  line-height: 1.5;
}

.ops-empty {
  padding: 24px 0;
  text-align: center;
  color: var(--app-text-sub);
}

.ops-task-list {
  max-height: 420px;
  overflow-y: auto;
}

.ops-task-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  padding: 12px 4px;
  border-bottom: 1px solid var(--app-border, #e5e7eb);
}

.ops-task-name {
  font-weight: 600;
  margin-bottom: 4px;
}

.ops-task-meta {
  color: var(--app-text-sub);
  font-size: 12px;
  line-height: 1.6;
  word-break: break-all;
}

.ops-audit-wrap {
  max-height: 460px;
  overflow: auto;
}

.ops-audit-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}

.ops-audit-table th,
.ops-audit-table td {
  border: 1px solid var(--app-border, #e5e7eb);
  padding: 6px 8px;
  text-align: left;
  vertical-align: top;
  word-break: break-all;
}

.ops-audit-table th {
  background: var(--app-bg-subtle, #f5f7fa);
  white-space: nowrap;
}

.ops-ok {
  color: #1c7a43;
  font-weight: 600;
}

.ops-fail {
  color: #b42318;
  font-weight: 600;
}
</style>
