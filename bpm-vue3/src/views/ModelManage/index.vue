<script setup lang="ts">
import { computed, h, onMounted, ref, watch } from 'vue'
import {
  NButton,
  NCard,
  NCheckbox,
  NDataTable,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NPagination,
  NSelect,
  NSpace,
  NTag,
  useMessage,
  type DataTableColumns,
  type SelectOption
} from 'naive-ui'
import { useDictStore } from '@/stores/dict'
import { showError } from '@/utils/feedback'
import type { ModelItem } from '@/api/types'
import { useModelList } from '@/composables/useModelList'
import { useModelCreate } from '@/composables/useModelCreate'
import { useModelCopy } from '@/composables/useModelCopy'
import { useModelEdit } from '@/composables/useModelEdit'
import { DEPLOYED_DELETE_ERROR, useModelDelete } from '@/composables/useModelDelete'
import {
  DEPLOYED_DEPLOY_ERROR,
  DEPLOY_EMPTY_ERROR,
  useModelDeploy
} from '@/composables/useModelDeploy'
import {
  RUNNING_OFFLINE_ERROR,
  UNDEPLOYED_OFFLINE_ERROR,
  useModelOffline
} from '@/composables/useModelOffline'
import { useModelImport } from '@/composables/useModelImport'
import { useModelExport } from '@/composables/useModelExport'
import { useModelView } from '@/composables/useModelView'

const dict = useDictStore()
const message = useMessage()
const { query, list, total, loading, load, search, reset, setPage, setPageSize } = useModelList()
const {
  visible: createVisible,
  submitting: createSubmitting,
  form: createForm,
  open: openCreate,
  close: closeCreate,
  submit: submitCreate
} = useModelCreate(() => void load())

/**
 * 表格多选状态（T-16 起）：旧页面复选框本就支持多选，部署可批量；
 * 复制/编辑/删除则要求“恰好一条”，由 selectedModel 只在单选时返回行来统一约束。
 */
const selectedIds = ref<number[]>([])
const selectedModel = computed(() =>
  selectedIds.value.length === 1
    ? (list.value.find((row) => row.modelId === selectedIds.value[0]) ?? null)
    : null
)
/** 当前选中的全部行（保持列表顺序），供部署批量使用 */
const selectedRows = computed(() =>
  list.value.filter((row) => selectedIds.value.includes(row.modelId))
)

// 列表刷新/筛选后剔除已不在当前页的选中行，避免操作来源于过期行
watch(list, (rows) => {
  if (selectedIds.value.length === 0) return
  const validIds = new Set(rows.map((row) => row.modelId))
  selectedIds.value = selectedIds.value.filter((id) => validIds.has(id))
})

const {
  visible: copyVisible,
  submitting: copySubmitting,
  form: copyForm,
  open: openCopy,
  close: closeCopy,
  submit: submitCopy
} = useModelCopy(() => {
  selectedIds.value = []
  void load()
})

const { submitting: editSubmitting, edit: editModel } = useModelEdit()
const { submitting: deleteSubmitting, remove: removeModel } = useModelDelete()
const { submitting: deploySubmitting, deploy: deployFlow } = useModelDeploy()
const { submitting: offlineSubmitting, offline: offlineFlow } = useModelOffline()
const { submitting: importSubmitting, submit: submitImport } = useModelImport()
const { submitting: exportSubmitting, exportFlow } = useModelExport()
const { view: viewFlow } = useModelView()

/** 删除确认弹层状态：先记录目标行，确认后才执行 composable 校验与删除 */
const deleteVisible = ref(false)
const deleteTarget = ref<ModelItem | null>(null)

/** 部署确认弹层状态 */
const deployVisible = ref(false)

/** 下线确认弹层状态：先记录目标行，确认后才执行 composable 校验与下线 */
const offlineVisible = ref(false)
const offlineTarget = ref<ModelItem | null>(null)

/** 导入弹层状态：系统别 + 文件，提交前由 composable 做前端预校验 */
const importVisible = ref(false)
const importSystemId = ref('')
const importFile = ref<File | null>(null)

/** 查询区系统别下拉：字典选项前加"全部"项（value 为空串代表不筛选） */
const systemOptions = computed<SelectOption[]>(() => [
  { label: '全部', value: '' },
  ...dict.options.map((item) => ({ label: item.label, value: item.value }))
])

/** 新增弹层系统别下拉：无"全部"项（必须选一个系统） */
const createSystemOptions = computed<SelectOption[]>(() =>
  dict.options.map((item) => ({ label: item.label, value: item.value }))
)

/** 部署状态下拉选项，对齐旧页面 ProcDefManage.html 的 depStat */
const deployStatusOptions = [
  { label: '全部', value: '' },
  { label: '未部署', value: '0' },
  { label: '已部署', value: '1' }
]

/** 每页条数选项 */
const pageSizeOptions = [5, 10, 20, 50]

/** 表格列：业务字段与顺序对齐旧页面 ProcDefManage.html，首列为 T-13 复制新增的单选列 */
const columns: DataTableColumns<ModelItem> = [
  {
    title: '选择',
    key: 'select',
    width: 64,
    render: (row) =>
      h(NCheckbox, {
        checked: selectedIds.value.includes(row.modelId),
        'onUpdate:checked': (checked: boolean) => {
          selectedIds.value = checked
            ? [...selectedIds.value, row.modelId]
            : selectedIds.value.filter((id) => id !== row.modelId)
        }
      })
  },
  { title: '系统别', key: 'systemName', render: (row) => row.systemName ?? '-' },
  { title: '流程名称', key: 'modelName', render: (row) => row.modelName },
  { title: '创建人', key: 'creUserName', render: (row) => row.creUserName ?? '-' },
  {
    title: '创建时间',
    key: 'creTime',
    render: (row) => (row.creTime ? row.creTime.substring(0, 19) : '-')
  },
  {
    title: '流程状态',
    key: 'depStatus',
    render: (row) =>
      h(
        NTag,
        { type: row.depStatus === '1' ? 'success' : 'default', size: 'small' },
        { default: () => (row.depStatus === '1' ? '已部署' : '未部署') }
      )
  },
  { title: '运行中实例数', key: 'instCount', render: (row) => row.instCount ?? '0' }
]

/** 提交新增：错误由 NMessage 统一展示（文案来自后端或本地校验） */
async function handleCreate(): Promise<void> {
  try {
    await submitCreate()
    message.success('新增成功，正在打开设计器')
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '新增失败')
  }
}

/** 打开复制弹层：未选中或选中行已失效时给出提示 */
function openCopyDialog(): void {
  if (!selectedModel.value) {
    message.warning('请选择一条记录')
    return
  }
  openCopy(selectedModel.value)
}

/** 提交复制：错误由 NMessage 统一展示（文案来自本地校验或后端 resMsg） */
async function handleCopy(): Promise<void> {
  try {
    await submitCopy()
    message.success('复制成功，正在打开设计器')
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '复制失败')
  }
}

/** 编辑：状态校验通过后进入设计器；错误文案来自本地状态判断或后端 checkModelStat */
async function handleEdit(): Promise<void> {
  const row = selectedModel.value
  if (!row) {
    message.warning('请选择一条记录')
    return
  }
  try {
    await editModel(row)
    message.success('正在打开设计器')
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '编辑失败')
  }
}

/** 打开删除确认：已部署流程沿用旧页前置提示，不进入确认弹层 */
function openDeleteDialog(): void {
  const row = selectedModel.value
  if (!row) {
    message.warning('请选择一条记录')
    return
  }
  if (row.depStatus === '1') {
    showError(message, DEPLOYED_DELETE_ERROR)
    return
  }
  deleteTarget.value = row
  deleteVisible.value = true
}

/** 确认删除：复用 composable 的服务端状态复核，成功后清理选中并刷新列表 */
async function handleDelete(): Promise<void> {
  const target = deleteTarget.value
  if (!target) {
    deleteVisible.value = false
    return
  }
  try {
    await removeModel(target)
    deleteVisible.value = false
    deleteTarget.value = null
    selectedIds.value = []
    message.success('删除成功')
    await load()
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '删除失败')
  }
}

/** 打开部署确认：已部署流程沿用旧页前置提示，不进入确认弹层 */
function openDeployDialog(): void {
  const rows = selectedRows.value
  if (rows.length === 0) {
    message.warning(DEPLOY_EMPTY_ERROR)
    return
  }
  if (rows.some((row) => row.depStatus === '1')) {
    showError(message, DEPLOYED_DEPLOY_ERROR)
    return
  }
  deployVisible.value = true
}

/** 确认部署：复用 composable 的批量拼接与文本判定，成功后清选中并刷新列表 */
async function handleDeploy(): Promise<void> {
  const rows = selectedRows.value
  if (rows.length === 0) {
    deployVisible.value = false
    return
  }
  try {
    const result = await deployFlow(rows)
    deployVisible.value = false
    selectedIds.value = []
    message.success(result || '部署成功')
    await load()
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '部署失败')
  }
}

/** 打开下线确认：未部署/有实例沿用旧页与后端前置提示，不进入确认弹层 */
function openOfflineDialog(): void {
  const row = selectedModel.value
  if (!row) {
    message.warning('请选择一条记录')
    return
  }
  if (row.depStatus !== '1') {
    showError(message, UNDEPLOYED_OFFLINE_ERROR)
    return
  }
  if (Number(row.instCount ?? 0) > 0) {
    showError(message, RUNNING_OFFLINE_ERROR)
    return
  }
  offlineTarget.value = row
  offlineVisible.value = true
}

/** 确认下线：复用 composable 的状态拦截与文本判定，成功后清选中并刷新列表 */
async function handleOffline(): Promise<void> {
  const target = offlineTarget.value
  if (!target) {
    offlineVisible.value = false
    return
  }
  try {
    const result = await offlineFlow(target)
    offlineVisible.value = false
    offlineTarget.value = null
    selectedIds.value = []
    message.success(result || '下线成功')
    await load()
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '下线失败')
  }
}

/** 打开导入弹层：重置系统别与文件，避免上次残留 */
function openImportDialog(): void {
  importSystemId.value = ''
  importFile.value = null
  importVisible.value = true
}

/** 文件选择变化：只取第一个文件，交给 composable 在提交时做预校验 */
function onImportFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  importFile.value = input.files?.[0] ?? null
}

/** 提交导入：预校验与后端 resMsg 判定在 composable，成功回显文案并刷新列表 */
async function handleImport(): Promise<void> {
  try {
    const result = await submitImport(importSystemId.value, importFile.value)
    importVisible.value = false
    message.success(result || '导入成功')
    await load()
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '导入失败')
  }
}

/** 导出：先做状态校验再下载 .bpmn，中文错误文案来自本地或后端 */
async function handleExport(): Promise<void> {
  const row = selectedModel.value
  if (!row) {
    message.warning('请选择一条记录')
    return
  }
  try {
    const filename = await exportFlow(row)
    message.success(`导出成功：${filename}`)
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '导出失败')
  }
}

/** 查看流程图：不做状态拦截，直接进入设计器只读查看态（T-20） */
function handleView(): void {
  const row = selectedModel.value
  if (!row) {
    message.warning('请选择一条记录')
    return
  }
  try {
    viewFlow(row)
  } catch (err) {
    showError(message, err instanceof Error ? err.message : '查看流程图失败')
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
  openCreate,
  openCopy: openCopyDialog,
  handleEdit,
  openDeleteDialog,
  handleDelete,
  openDeployDialog,
  handleDeploy,
  openOfflineDialog,
  handleOffline,
  openImportDialog,
  handleImport,
  handleExport,
  handleView
})
</script>

<template>
  <n-card class="model-card">
    <!-- 操作图标（内联 SVG，避免引入额外图标依赖） -->
    <svg class="action-icon-sprite" aria-hidden="true" focusable="false">
      <symbol id="model-icon-plus" viewBox="0 0 24 24"><line x1="12" y1="5" x2="12" y2="19" /><line x1="5" y1="12" x2="19" y2="12" /></symbol>
      <symbol id="model-icon-upload" viewBox="0 0 24 24"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" /><polyline points="17 8 12 3 7 8" /><line x1="12" y1="3" x2="12" y2="15" /></symbol>
      <symbol id="model-icon-search" viewBox="0 0 24 24"><circle cx="11" cy="11" r="7" /><line x1="21" y1="21" x2="16.7" y2="16.7" /></symbol>
      <symbol id="model-icon-refresh" viewBox="0 0 24 24"><path d="M3 12a9 9 0 0 1 15-6.7L21 8" /><path d="M21 3v5h-5" /><path d="M21 12a9 9 0 0 1-15 6.7L3 16" /><path d="M3 21v-5h5" /></symbol>
      <symbol id="model-icon-edit" viewBox="0 0 24 24"><path d="M12 20h9" /><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z" /></symbol>
      <symbol id="model-icon-copy" viewBox="0 0 24 24"><rect x="9" y="9" width="12" height="12" rx="2" /><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1" /></symbol>
      <symbol id="model-icon-rocket" viewBox="0 0 24 24"><path d="M4.5 16.5c-1.5 1.3-2 5-2 5s3.7-.5 5-2c.7-.8.7-2 0-2.8a2 2 0 0 0-3-.2Z" /><path d="M12 15l-3-3a22 22 0 0 1 2-3.9A12.7 12.7 0 0 1 22 2c0 2.8-.8 8-6 11a22 22 0 0 1-4 2Z" /><path d="M9 12H4s.5-2.9 2-4c1.5-1 5 0 5 0" /><path d="M12 15v5s2.9-.5 4-2c1-1.5 0-5 0-5" /></symbol>
      <symbol id="model-icon-offline" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9" /><line x1="8" y1="12" x2="16" y2="12" /></symbol>
      <symbol id="model-icon-download" viewBox="0 0 24 24"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" /><polyline points="7 10 12 15 17 10" /><line x1="12" y1="15" x2="12" y2="3" /></symbol>
      <symbol id="model-icon-eye" viewBox="0 0 24 24"><path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12Z" /><circle cx="12" cy="12" r="3" /></symbol>
      <symbol id="model-icon-trash" viewBox="0 0 24 24"><polyline points="3 6 5 6 21 6" /><path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6" /><path d="M10 11v6M14 11v6" /><path d="M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2" /></symbol>
    </svg>

    <template #header>
      <div class="model-header">
        <div class="model-title">
          <div class="model-title__main">流程定义管理</div>
          <div class="model-title__sub">管理流程定义、部署状态与运行实例</div>
        </div>
        <n-space align="center" :size="8" class="model-header__actions">
          <n-button type="primary" data-action="create" @click="openCreate">
            <span class="action-btn">
              <svg class="action-icon" aria-hidden="true"><use href="#model-icon-plus" /></svg>
              <span>新增</span>
            </span>
          </n-button>
          <n-button data-action="import" @click="openImportDialog">
            <span class="action-btn">
              <svg class="action-icon" aria-hidden="true"><use href="#model-icon-upload" /></svg>
              <span>导入</span>
            </span>
          </n-button>
        </n-space>
      </div>
    </template>

    <n-space vertical :size="14">
      <!-- 查询区：系统别 / 流程名称 / 部署状态，对齐旧页面三个筛选条件 -->
      <div class="model-filter">
        <n-select
          v-model:value="query.systemId"
          :options="systemOptions"
          placeholder="系统别"
          clearable
          style="width: 180px"
        />
        <n-input
          v-model:value="query.modelName"
          placeholder="流程名称"
          clearable
          style="width: 220px"
        />
        <n-select
          v-model:value="query.deployStatus"
          :options="deployStatusOptions"
          placeholder="流程状态"
          clearable
          style="width: 150px"
        />
        <div class="model-filter__actions">
          <n-button type="primary" data-action="search" :loading="loading" @click="search">
            <span class="action-btn">
              <svg class="action-icon" aria-hidden="true"><use href="#model-icon-search" /></svg>
              <span>查询</span>
            </span>
          </n-button>
          <n-button data-action="reset" @click="reset">
            <span class="action-btn">
              <svg class="action-icon" aria-hidden="true"><use href="#model-icon-refresh" /></svg>
              <span>重置</span>
            </span>
          </n-button>
        </div>
      </div>

      <!-- 行级操作工具条：选择状态 + 分组操作，危险操作右置 -->
      <div class="model-toolbar">
        <div class="model-toolbar__left">
          <span
            class="selection-chip"
            :class="{ 'selection-chip--active': selectedIds.length > 0 }"
            data-selection-chip
          >
            <template v-if="selectedIds.length > 0">已选 {{ selectedIds.length }} 项</template>
            <template v-else>未选择记录</template>
          </span>
          <span class="toolbar-divider" aria-hidden="true" />
          <div class="model-toolbar__group">
            <n-button
              size="small"
              data-action="edit"
              :loading="editSubmitting"
              :disabled="!selectedModel"
              @click="handleEdit"
            >
              <span class="action-btn">
                <svg class="action-icon" aria-hidden="true"><use href="#model-icon-edit" /></svg>
                <span>编辑</span>
              </span>
            </n-button>
            <n-button size="small" data-action="copy" :disabled="!selectedModel" @click="openCopyDialog">
              <span class="action-btn">
                <svg class="action-icon" aria-hidden="true"><use href="#model-icon-copy" /></svg>
                <span>复制新增</span>
              </span>
            </n-button>
            <span class="toolbar-divider" aria-hidden="true" />
            <n-button
              size="small"
              data-action="deploy"
              :loading="deploySubmitting"
              :disabled="selectedRows.length === 0"
              @click="openDeployDialog"
            >
              <span class="action-btn">
                <svg class="action-icon" aria-hidden="true"><use href="#model-icon-rocket" /></svg>
                <span>部署</span>
              </span>
            </n-button>
            <n-button
              size="small"
              data-action="offline"
              :loading="offlineSubmitting"
              :disabled="!selectedModel"
              @click="openOfflineDialog"
            >
              <span class="action-btn">
                <svg class="action-icon" aria-hidden="true"><use href="#model-icon-offline" /></svg>
                <span>下线</span>
              </span>
            </n-button>
            <span class="toolbar-divider" aria-hidden="true" />
            <n-button
              size="small"
              data-action="export"
              :loading="exportSubmitting"
              :disabled="!selectedModel"
              @click="handleExport"
            >
              <span class="action-btn">
                <svg class="action-icon" aria-hidden="true"><use href="#model-icon-download" /></svg>
                <span>导出</span>
              </span>
            </n-button>
            <n-button size="small" data-action="view" :disabled="!selectedModel" @click="handleView">
              <span class="action-btn">
                <svg class="action-icon" aria-hidden="true"><use href="#model-icon-eye" /></svg>
                <span>查看流程图</span>
              </span>
            </n-button>
          </div>
        </div>
        <n-button
          size="small"
          type="error"
          secondary
          data-action="delete"
          :disabled="!selectedModel"
          @click="openDeleteDialog"
        >
          <span class="action-btn">
            <svg class="action-icon" aria-hidden="true"><use href="#model-icon-trash" /></svg>
            <span>删除</span>
          </span>
        </n-button>
      </div>

      <!-- 列表区：数据来自 /api/models JSON 接口，不解析 HTML -->
      <n-data-table
        :columns="columns"
        :data="list"
        :loading="loading"
        :bordered="false"
        :single-line="false"
        :row-key="(row: ModelItem) => row.modelId"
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

    <!-- 新增弹层：字段对齐旧页面 addProcLayer（系统别 / 流程名称 / 流程描述） -->
    <n-modal
      v-model:show="createVisible"
      preset="card"
      title="新增流程"
      style="width: 460px"
      :mask-closable="false"
    >
      <n-form label-placement="left" label-width="80">
        <n-form-item label="系统别">
          <n-select
            v-model:value="createForm.systemId"
            :options="createSystemOptions"
            placeholder="请选择系统别"
          />
        </n-form-item>
        <n-form-item label="流程名称">
          <n-input v-model:value="createForm.modelName" placeholder="请输入流程名称" />
        </n-form-item>
        <n-form-item label="流程描述">
          <n-input
            v-model:value="createForm.modelDesc"
            type="textarea"
            placeholder="请输入流程描述"
            :autosize="{ minRows: 3, maxRows: 6 }"
          />
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="closeCreate">取消</n-button>
          <n-button type="primary" :loading="createSubmitting" @click="handleCreate">创建</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- 复制弹层：字段对齐旧页面 copyProcLayer（源流程只读 + 系统别 / 新名称 / 新描述） -->
    <n-modal
      v-model:show="copyVisible"
      preset="card"
      title="复制流程"
      style="width: 460px"
      :mask-closable="false"
    >
      <n-form label-placement="left" label-width="80">
        <n-form-item label="原流程">
          <n-input :value="copyForm.sourceModelName" disabled />
        </n-form-item>
        <n-form-item label="系统别">
          <n-select
            v-model:value="copyForm.systemId"
            :options="createSystemOptions"
            placeholder="请选择系统别"
          />
        </n-form-item>
        <n-form-item label="流程名称">
          <n-input v-model:value="copyForm.modelName" placeholder="请输入流程名称" />
        </n-form-item>
        <n-form-item label="流程描述">
          <n-input
            v-model:value="copyForm.modelDesc"
            type="textarea"
            placeholder="请输入流程描述"
            :autosize="{ minRows: 3, maxRows: 6 }"
          />
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="closeCopy">取消</n-button>
          <n-button type="primary" :loading="copySubmitting" @click="handleCopy">创建</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- 删除确认弹层：避免误删，确认后才执行 checkModelStat + deleteModel -->
    <n-modal
      v-model:show="deleteVisible"
      preset="card"
      title="删除流程"
      style="width: 420px"
      :mask-closable="false"
    >
      <div>确定删除流程“{{ deleteTarget?.modelName }}”吗？删除后不可恢复。</div>
      <template #footer>
        <n-space justify="end">
          <n-button @click="deleteVisible = false">取消</n-button>
          <n-button type="error" :loading="deleteSubmitting" @click="handleDelete">删除</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- 部署确认弹层：支持多选，列出待部署流程，确认后批量拼接 id:name 调存量部署接口 -->
    <n-modal
      v-model:show="deployVisible"
      preset="card"
      title="部署流程"
      style="width: 460px"
      :mask-closable="false"
    >
      <div>部署后流程不可修改（仍可查看流程图），确定部署以下流程吗？</div>
      <ul>
        <li v-for="row in selectedRows" :key="row.modelId">{{ row.modelName }}</li>
      </ul>
      <template #footer>
        <n-space justify="end">
          <n-button @click="deployVisible = false">取消</n-button>
          <n-button type="primary" :loading="deploySubmitting" @click="handleDeploy">部署</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- 下线确认弹层：已部署且无运行实例时才进入，确认后调存量 offlineModel -->
    <n-modal
      v-model:show="offlineVisible"
      preset="card"
      title="下线流程"
      style="width: 420px"
      :mask-closable="false"
    >
      <div>确定下线流程“{{ offlineTarget?.modelName }}”吗？下线后需重新部署才能使用。</div>
      <template #footer>
        <n-space justify="end">
          <n-button @click="offlineVisible = false">取消</n-button>
          <n-button type="warning" :loading="offlineSubmitting" @click="handleOffline">下线</n-button>
        </n-space>
      </template>
    </n-modal>

    <!-- 导入弹层：字段对齐旧页面 importProcLayer（系统别 + .bpmn 文件） -->
    <n-modal
      v-model:show="importVisible"
      preset="card"
      title="导入流程"
      style="width: 460px"
      :mask-closable="false"
    >
      <n-form label-placement="left" label-width="80">
        <n-form-item label="系统别">
          <n-select
            v-model:value="importSystemId"
            :options="createSystemOptions"
            placeholder="请选择系统别"
          />
        </n-form-item>
        <n-form-item label="流程文件">
          <input
            class="import-file-input"
            type="file"
            accept=".bpmn,.bpmn20.xml"
            @change="onImportFileChange"
          />
        </n-form-item>
      </n-form>
      <div>请选择包含图片信息（用于坐标定位）的 .bpmn 文件。</div>
      <template #footer>
        <n-space justify="end">
          <n-button @click="importVisible = false">取消</n-button>
          <n-button type="primary" :loading="importSubmitting" @click="handleImport">导入</n-button>
        </n-space>
      </template>
    </n-modal>
  </n-card>
</template>

<style scoped>
.action-icon-sprite {
  position: absolute;
  width: 0;
  height: 0;
  overflow: hidden;
}

.action-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.action-icon {
  width: 14px;
  height: 14px;
  flex: none;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.model-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  width: 100%;
}

.model-title__main {
  font-size: 20px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--app-text, #0f172a);
}

.model-title__sub {
  margin-top: 4px;
  font-size: 13px;
  color: var(--app-text-mute, #64748b);
}

.model-filter {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  padding-bottom: 2px;
}

.model-filter__actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: 2px;
}

.model-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding-top: 14px;
  border-top: 1px dashed var(--app-border, #e2e8f0);
}

.model-toolbar__left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 6px;
  min-width: 0;
}

.model-toolbar__group {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.selection-chip {
  display: inline-flex;
  align-items: center;
  height: 26px;
  padding: 0 10px;
  border-radius: 999px;
  border: 1px solid var(--app-border, #e2e8f0);
  background: var(--app-item, #f8fafc);
  color: var(--app-text-mute, #64748b);
  font-size: 12px;
  white-space: nowrap;
}

.selection-chip--active {
  color: var(--app-indigo, #2563eb);
  border-color: var(--app-border-hover, #93c5fd);
  background: var(--app-item, #eff6ff);
  font-weight: 500;
}

.toolbar-divider {
  width: 1px;
  height: 20px;
  flex: none;
  margin: 0 4px;
  background: var(--app-border, #e2e8f0);
}
</style>
