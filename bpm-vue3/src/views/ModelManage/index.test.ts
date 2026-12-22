import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { h, isVNode } from 'vue'
import type { ModelItem, PageResult } from '@/api/types'

const ensureLoaded = vi.fn()
const messageSuccess = vi.fn()
const messageError = vi.fn()
const messageWarning = vi.fn()
const openCreate = vi.fn()
const submitCreate = vi.fn()
const openCopy = vi.fn()
const submitCopy = vi.fn()
const editModel = vi.fn()
const removeModel = vi.fn()
const deployFlow = vi.fn()
const offlineFlow = vi.fn()
const importFlow = vi.fn()
const exportFlow = vi.fn()
const viewFlow = vi.fn()

const list: ModelItem[] = [
  {
    modelId: 1,
    systemId: 4,
    systemName: '演示',
    modelName: '报销流程',
    creUserName: 'ADMIN',
    creTime: '2026-12-15 10:00:00',
    depStatus: '1',
    instCount: '2',
    instId: null,
    defId: 'demo:1:1'
  },
  {
    modelId: 2,
    systemId: 4,
    systemName: '演示',
    modelName: '请假流程',
    creUserName: 'zhangsan',
    creTime: '2026-12-14 09:30:00',
    depStatus: '0',
    instCount: '0',
    instId: null,
    defId: null
  }
]

const page: PageResult<ModelItem> = { list, total: 2, pageNum: 1, pageSize: 10 }

vi.mock('@/api/model', () => ({
  listModels: vi.fn()
}))

vi.mock('@/stores/dict', () => ({
  useDictStore: () => ({
    options: [{ label: '演示', value: '4' }],
    ensureLoaded
  })
}))

vi.mock('@/composables/useModelCreate', () => ({
  useModelCreate: () => ({
    // 模板会直接解包 ref；mock 里给普通布尔值，避免弹层被误判为显示
    visible: false,
    submitting: false,
    form: { systemId: '', modelName: '', modelDesc: '' },
    open: openCreate,
    close: vi.fn(),
    submit: submitCreate
  })
}))

vi.mock('@/composables/useModelCopy', () => ({
  useModelCopy: () => ({
    visible: false,
    submitting: false,
    form: {
      sourceModelId: null,
      sourceModelName: '',
      systemId: '',
      modelName: '',
      modelDesc: ''
    },
    open: openCopy,
    close: vi.fn(),
    submit: submitCopy
  })
}))

vi.mock('@/composables/useModelEdit', () => ({
  useModelEdit: () => ({
    // 模板会直接解包 ref；这里给普通布尔值，避免 {value:false} 被当作 truthy loading
    submitting: false,
    edit: editModel
  })
}))

vi.mock('@/composables/useModelDelete', () => ({
  DEPLOYED_DELETE_ERROR: '流程已部署无法删除，请先下线该流程！',
  useModelDelete: () => ({
    submitting: false,
    remove: removeModel
  })
}))

vi.mock('@/composables/useModelDeploy', () => ({
  DEPLOYED_DEPLOY_ERROR: '流程已在部署状态！',
  DEPLOY_EMPTY_ERROR: '请选择要部署的流程',
  useModelDeploy: () => ({
    submitting: false,
    deploy: deployFlow
  })
}))

vi.mock('@/composables/useModelOffline', () => ({
  UNDEPLOYED_OFFLINE_ERROR: '只有已部署的流程才能下线！',
  RUNNING_OFFLINE_ERROR: '该流程有正在运行中的实例，无法下线！',
  useModelOffline: () => ({
    submitting: false,
    offline: offlineFlow
  })
}))

vi.mock('@/composables/useModelImport', () => ({
  useModelImport: () => ({
    submitting: false,
    submit: importFlow
  })
}))

vi.mock('@/composables/useModelExport', () => ({
  useModelExport: () => ({
    submitting: false,
    exportFlow
  })
}))

vi.mock('@/composables/useModelView', () => ({
  useModelView: () => ({
    view: viewFlow
  })
}))

vi.mock('naive-ui', () => ({
  useMessage: () => ({ success: messageSuccess, error: messageError, warning: messageWarning }),
  NCard: {
    name: 'NCard',
    template: '<div class="n-card"><slot name="header" /><slot /></div>',
    props: ['title']
  },
  NCheckbox: {
    name: 'NCheckbox',
    template:
      '<input class="n-checkbox" type="checkbox" :checked="checked" @change="$emit(\'update:checked\', $event.target.checked)" />',
    props: ['checked'],
    emits: ['update:checked']
  },
  NModal: {
    name: 'NModal',
    template: '<div class="n-modal" v-if="show"><slot /><slot name="footer" /></div>',
    props: ['show', 'preset', 'title', 'maskClosable']
  },
  NForm: { template: '<form class="n-form"><slot /></form>' },
  NFormItem: { template: '<div class="n-form-item"><slot /></div>', props: ['label', 'labelWidth'] },
  NSpace: { template: '<div class="n-space"><slot /></div>', props: ['align', 'justify', 'size', 'vertical'] },
  NSelect: {
    name: 'NSelect',
    template: '<select class="n-select" :value="value" @change="$emit(\'update:value\', $event.target.value)"><option v-for="o in options" :key="o.value" :value="o.value">{{ o.label }}</option></select>',
    props: ['value', 'options', 'placeholder', 'clearable'],
    emits: ['update:value']
  },
  NInput: {
    name: 'NInput',
    template: '<input class="n-input" :value="value" @input="$emit(\'update:value\', $event.target.value)" />',
    props: ['value', 'placeholder', 'clearable', 'disabled', 'type', 'autosize'],
    emits: ['update:value']
  },
  NButton: {
    name: 'NButton',
    template: '<button class="n-button" :disabled="disabled || loading"><slot /></button>',
    props: ['type', 'loading', 'disabled']
  },
  NDataTable: {
    name: 'NDataTable',
    props: ['columns', 'data', 'loading', 'bordered', 'singleLine', 'rowKey'],
    setup(props: {
      columns: Array<{ key: string; title: string; render?: (row: ModelItem) => unknown }>
      data: ModelItem[]
    }) {
      // 用渲染函数才能把列里的 NCheckbox/NTag VNode 真正挂载出来
      const cell = (
        column: { key: string; render?: (row: ModelItem) => unknown },
        row: ModelItem
      ): unknown => {
        const value = column.render ? column.render(row) : row[column.key as keyof ModelItem]
        if (isVNode(value)) return value
        const vn = value as { children?: { default?: () => unknown } } | null
        if (vn && typeof vn.children?.default === 'function') {
          return vn.children.default()
        }
        return value
      }
      return () =>
        h('table', { class: 'n-data-table' }, [
          h('thead', [h('tr', props.columns.map((c) => h('th', c.title)))]),
          h(
            'tbody',
            props.data.map((row) =>
              h('tr', props.columns.map((c) => h('td', [cell(c, row) as never])))
            )
          )
        ])
    }
  },
  NPagination: {
    name: 'NPagination',
    template: '<div class="n-pagination">{{ itemCount }}</div>',
    props: ['page', 'pageSize', 'itemCount', 'pageSizes', 'showSizePicker']
  },
  NTag: {
    name: 'NTag',
    template: '<span class="n-tag"><slot /></span>',
    props: ['type', 'size']
  }
}))

import { listModels } from '@/api/model'
import ModelManageView from './index.vue'

const mockedListModels = vi.mocked(listModels)

function flush(): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

function actionButton(wrapper: VueWrapper, action: string) {
  const button = wrapper.find(`[data-action="${action}"]`)
  expect(button.exists()).toBe(true)
  return button
}

describe('ModelManageView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedListModels.mockResolvedValue(page)
  })

  it('挂载时加载列表并确保字典已加载', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    expect(mockedListModels).toHaveBeenCalledTimes(1)
    expect(ensureLoaded).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('渲染流程定义列（不含设计器/流程图列）并展示数据', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const headers = wrapper.findAll('.n-data-table th').map((h) => h.text())
    expect(headers).toEqual([
      '选择',
      '系统别',
      '流程名称',
      '创建人',
      '创建时间',
      '流程状态',
      '运行中实例数'
    ])

    const cells = wrapper.findAll('.n-data-table td').map((td) => td.text())
    expect(cells).toContain('报销流程')
    expect(cells).toContain('请假流程')
    expect(cells).toContain('2026-12-15 10:00:00')
    expect(cells).toContain('已部署')
    expect(cells).toContain('未部署')
    wrapper.unmount()
  })

  it('操作区按标题动作 / 筛选 / 表格工具条分组布局', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    expect(wrapper.find('.model-header [data-action="create"]').exists()).toBe(true)
    expect(wrapper.find('.model-header [data-action="import"]').exists()).toBe(true)
    expect(wrapper.find('.model-filter [data-action="search"]').exists()).toBe(true)
    expect(wrapper.find('.model-filter [data-action="reset"]').exists()).toBe(true)
    expect(wrapper.find('.model-toolbar [data-action="edit"]').exists()).toBe(true)
    expect(wrapper.find('.model-toolbar [data-action="delete"]').exists()).toBe(true)
    expect(wrapper.find('[data-selection-chip]').text()).toBe('未选择记录')
    wrapper.unmount()
  })

  it('系统别下拉在字典选项前含"全部"项', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const selects = wrapper.findAll('.n-select')
    const systemOptions = selects[0].findAll('option').map((o) => o.text())
    expect(systemOptions).toEqual(['全部', '演示'])
    wrapper.unmount()
  })

  it('部署状态下拉含全部/未部署/已部署', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const selects = wrapper.findAll('.n-select')
    const deployOptions = selects[1].findAll('option').map((o) => o.text())
    expect(deployOptions).toEqual(['全部', '未部署', '已部署'])
    wrapper.unmount()
  })

  it('点击查询触发列表重新加载（回到第一页）', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    expect(mockedListModels).toHaveBeenCalledTimes(1)

    await actionButton(wrapper, 'search').trigger('click')
    await flush()

    expect(mockedListModels).toHaveBeenCalledTimes(2)
    expect(mockedListModels).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10 })
    wrapper.unmount()
  })

  it('点击重置清空筛选并重新加载', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    await actionButton(wrapper, 'reset').trigger('click')
    await flush()

    expect(mockedListModels).toHaveBeenLastCalledWith({ pageNum: 1, pageSize: 10 })
    wrapper.unmount()
  })

  it('点击新增按钮打开弹层', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    await actionButton(wrapper, 'create').trigger('click')
    expect(openCreate).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('未选择记录时复制新增按钮禁用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const copyButton = actionButton(wrapper, 'copy')
    expect(copyButton.text()).toBe('复制新增')
    expect(copyButton.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('勾选一条记录后点击复制新增，携带该行打开复制弹层', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    await wrapper.find('.n-checkbox').setValue(true)
    await actionButton(wrapper, 'copy').trigger('click')

    expect(openCopy).toHaveBeenCalledTimes(1)
    expect(openCopy).toHaveBeenCalledWith(list[0])
    wrapper.unmount()
  })

  it('未选择记录时编辑按钮禁用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const editButton = actionButton(wrapper, 'edit')
    expect(editButton.text()).toBe('编辑')
    expect(editButton.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('勾选未部署记录后点击编辑，携带该行进入状态校验', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    const checkboxes = wrapper.findAll('.n-checkbox')
    await checkboxes[1].setValue(true)
    await actionButton(wrapper, 'edit').trigger('click')

    expect(editModel).toHaveBeenCalledTimes(1)
    expect(editModel).toHaveBeenCalledWith(list[1])
    wrapper.unmount()
  })

  it('未选择记录时删除按钮禁用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const deleteButton = actionButton(wrapper, 'delete')
    expect(deleteButton.text()).toBe('删除')
    expect(deleteButton.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('勾选已部署记录点击删除，直接提示且不打开确认弹层', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    const checkboxes = wrapper.findAll('.n-checkbox')
    await checkboxes[0].setValue(true)
    await actionButton(wrapper, 'delete').trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith('流程已部署无法删除，请先下线该流程！', expect.objectContaining({ keepAliveOnHover: true }))
    expect(removeModel).not.toHaveBeenCalled()
    expect(wrapper.findAll('.n-modal')).toHaveLength(0)
    wrapper.unmount()
  })

  it('勾选未部署记录后确认删除，携带该行执行删除', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    const checkboxes = wrapper.findAll('.n-checkbox')
    await checkboxes[1].setValue(true)
    await actionButton(wrapper, 'delete').trigger('click')

    expect(wrapper.findAll('.n-modal')).toHaveLength(1)
    const modalButtons = wrapper.findAll('.n-modal .n-button')
    await modalButtons[1].trigger('click')

    expect(removeModel).toHaveBeenCalledTimes(1)
    expect(removeModel).toHaveBeenCalledWith(list[1])
    wrapper.unmount()
  })

  it('未选择记录时部署按钮禁用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const deployButton = actionButton(wrapper, 'deploy')
    expect(deployButton.text()).toBe('部署')
    expect(deployButton.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('勾选多条未部署流程后确认部署，携带全部选中行执行批量部署', async () => {
    const multiList: ModelItem[] = [
      { ...list[1] },
      { ...list[1], modelId: 3, modelName: '出差流程' }
    ]
    mockedListModels.mockResolvedValueOnce({ ...page, list: multiList, total: 2 })
    const wrapper = mount(ModelManageView)
    await flush()

    const checkboxes = wrapper.findAll('.n-checkbox')
    await checkboxes[0].setValue(true)
    await checkboxes[1].setValue(true)
    await actionButton(wrapper, 'deploy').trigger('click')

    expect(wrapper.findAll('.n-modal')).toHaveLength(1)
    expect(wrapper.find('.n-modal').text()).toContain('请假流程')
    expect(wrapper.find('.n-modal').text()).toContain('出差流程')

    const modalButtons = wrapper.findAll('.n-modal .n-button')
    await modalButtons[1].trigger('click')

    expect(deployFlow).toHaveBeenCalledTimes(1)
    expect(deployFlow).toHaveBeenCalledWith(multiList)
    wrapper.unmount()
  })

  it('勾选含已部署记录时点击部署直接提示，不打开确认弹层', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    const checkboxes = wrapper.findAll('.n-checkbox')
    await checkboxes[0].setValue(true)
    await checkboxes[1].setValue(true)
    await actionButton(wrapper, 'deploy').trigger('click')
    await flush()

    expect(messageError).toHaveBeenCalledWith('流程已在部署状态！', expect.objectContaining({ keepAliveOnHover: true }))
    expect(deployFlow).not.toHaveBeenCalled()
    expect(wrapper.findAll('.n-modal')).toHaveLength(0)
    wrapper.unmount()
  })

  it('勾选多条记录时复制/编辑/删除按钮禁用，部署按钮仍可用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    const checkboxes = wrapper.findAll('.n-checkbox')
    await checkboxes[0].setValue(true)
    await checkboxes[1].setValue(true)

    expect(actionButton(wrapper, 'copy').attributes('disabled')).toBeDefined()
    expect(actionButton(wrapper, 'edit').attributes('disabled')).toBeDefined()
    expect(actionButton(wrapper, 'delete').attributes('disabled')).toBeDefined()
    expect(actionButton(wrapper, 'deploy').attributes('disabled')).toBeUndefined()
    wrapper.unmount()
  })

  it('未选择记录时下线按钮禁用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const offlineButton = actionButton(wrapper, 'offline')
    expect(offlineButton.text()).toBe('下线')
    expect(offlineButton.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('勾选未部署记录点击下线，直接提示且不打开确认弹层', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    await wrapper.findAll('.n-checkbox')[1].setValue(true)
    await actionButton(wrapper, 'offline').trigger('click')

    expect(messageError).toHaveBeenCalledWith('只有已部署的流程才能下线！', expect.objectContaining({ keepAliveOnHover: true }))
    expect(offlineFlow).not.toHaveBeenCalled()
    expect(wrapper.findAll('.n-modal')).toHaveLength(0)
    wrapper.unmount()
  })

  it('勾选已部署但有实例的记录点击下线，直接提示且不打开确认弹层', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    await actionButton(wrapper, 'offline').trigger('click')

    expect(messageError).toHaveBeenCalledWith('该流程有正在运行中的实例，无法下线！', expect.objectContaining({ keepAliveOnHover: true }))
    expect(offlineFlow).not.toHaveBeenCalled()
    expect(wrapper.findAll('.n-modal')).toHaveLength(0)
    wrapper.unmount()
  })

  it('勾选已部署且无实例记录后确认下线，携带该行执行下线', async () => {
    const offlineList: ModelItem[] = [{ ...list[0], instCount: '0' }]
    mockedListModels.mockResolvedValueOnce({ ...page, list: offlineList, total: 1 })
    const wrapper = mount(ModelManageView)
    await flush()

    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    await actionButton(wrapper, 'offline').trigger('click')

    expect(wrapper.findAll('.n-modal')).toHaveLength(1)
    const modalButtons = wrapper.findAll('.n-modal .n-button')
    await modalButtons[1].trigger('click')

    expect(offlineFlow).toHaveBeenCalledTimes(1)
    expect(offlineFlow).toHaveBeenCalledWith(offlineList[0])
    wrapper.unmount()
  })

  it('点击导入按钮打开导入弹层', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const importButton = actionButton(wrapper, 'import')
    expect(importButton.text()).toBe('导入')

    await importButton.trigger('click')

    expect(wrapper.findAll('.n-modal')).toHaveLength(1)
    expect(wrapper.find('.n-modal .import-file-input').exists()).toBe(true)
    wrapper.unmount()
  })

  it('选择系统别与文件后提交导入，携带参数执行导入', async () => {
    const file = new File(['<definitions/>'], '报销流程.bpmn', { type: 'text/xml' })
    const wrapper = mount(ModelManageView)
    await flush()

    await actionButton(wrapper, 'import').trigger('click')
    const modal = wrapper.find('.n-modal')
    await modal.find('.n-select').setValue('4')

    const fileInput = modal.find('.import-file-input')
    Object.defineProperty(fileInput.element, 'files', { configurable: true, value: [file] })
    await fileInput.trigger('change')

    const modalButtons = modal.findAll('.n-button')
    await modalButtons[1].trigger('click')

    expect(importFlow).toHaveBeenCalledTimes(1)
    expect(importFlow).toHaveBeenCalledWith('4', file)
    wrapper.unmount()
  })

  it('未选择记录时导出按钮禁用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const exportButton = actionButton(wrapper, 'export')
    expect(exportButton.text()).toBe('导出')
    expect(exportButton.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('勾选一条记录后点击导出，携带该行执行导出并提示文件名', async () => {
    exportFlow.mockResolvedValueOnce('报销流程.bpmn')
    const wrapper = mount(ModelManageView)
    await flush()

    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    await actionButton(wrapper, 'export').trigger('click')
    await flush()

    expect(exportFlow).toHaveBeenCalledTimes(1)
    expect(exportFlow).toHaveBeenCalledWith(list[0])
    expect(messageSuccess).toHaveBeenCalledWith('导出成功：报销流程.bpmn')
    wrapper.unmount()
  })

  it('未选择记录时查看流程图按钮禁用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()
    const viewButton = actionButton(wrapper, 'view')
    expect(viewButton.text()).toBe('查看流程图')
    expect(viewButton.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('勾选已部署记录后点击查看流程图，仍可进入只读查看态（不拦截）', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    // 列表首行 depStatus='1'（已部署），查看流程图不做修改态拦截
    expect(list[0].depStatus).toBe('1')
    await wrapper.findAll('.n-checkbox')[0].setValue(true)
    await actionButton(wrapper, 'view').trigger('click')

    expect(viewFlow).toHaveBeenCalledTimes(1)
    expect(viewFlow).toHaveBeenCalledWith(list[0])
    wrapper.unmount()
  })

  it('勾选多条记录时查看流程图按钮禁用', async () => {
    const wrapper = mount(ModelManageView)
    await flush()

    const checkboxes = wrapper.findAll('.n-checkbox')
    await checkboxes[0].setValue(true)
    await checkboxes[1].setValue(true)

    expect(actionButton(wrapper, 'view').attributes('disabled')).toBeDefined()
    expect(viewFlow).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
