<script setup lang="ts">
import { NButton, NDescriptions, NDescriptionsItem, NDrawer, NEmpty, NSpace, NTimeline, NTimelineItem } from 'naive-ui'
import type { DetailField, HistoryItem } from '@/api/types'

/**
 * 任务详情/审批历史通用抽屉（U-03）。
 *
 * <p>统一封装「详情字段 + 审批历史时间线 + 查看流程轨迹入口」，我的待办详情、
 * 我的已办详情、待阅/已阅详情复用。详情字段由页面按场景注入，缺失值统一显示 '-'。</p>
 */
withDefaults(
  defineProps<{
    show: boolean
    title?: string
    /** 详情字段：label 展示名，value 由页面从详情数据映射后传入 */
    fields: Array<DetailField & { value?: string | number | null }>
    /** 审批历史时间线 */
    history?: HistoryItem[]
    historyLoading?: boolean
    /** 是否展示「查看流程轨迹」按钮 */
    showTrace?: boolean
    /** modelId 缺失时禁用轨迹按钮，给出中文提示而不跳坏地址 */
    traceDisabled?: boolean
    traceTip?: string
  }>(),
  {
    title: '流程详情',
    history: () => [],
    historyLoading: false,
    showTrace: true,
    traceDisabled: false,
    traceTip: ''
  }
)

const emit = defineEmits<{
  'update:show': [show: boolean]
  trace: []
}>()

function displayValue(value: string | number | null | undefined): string {
  const text = value === null || value === undefined ? '' : String(value).trim()
  return text || '-'
}

/** 时间线主标题：节点名 + 处理人 */
function historyTitle(item: HistoryItem): string {
  return displayValue(item.nodeName)
}

/** 时间线内容：接收/提交时间 + 处理意见 */
function historyContent(item: HistoryItem): string {
  const time = displayValue(item.submitDate || item.receiveDate)
  const comment = displayValue(item.comments)
  return `${time} ${comment}`
}
</script>

<template>
  <n-drawer
    :show="show"
    :width="520"
    placement="right"
    @update:show="(value: boolean) => emit('update:show', value)"
  >
    <div class="detail-header">
      <h3>{{ title }}</h3>
      <n-button quaternary circle @click="emit('update:show', false)">×</n-button>
    </div>

    <div class="detail-body">
      <n-descriptions bordered :column="1" size="small" label-placement="left">
        <n-descriptions-item v-for="field in fields" :key="field.key" :label="field.label">
          {{ displayValue(field.value) }}
        </n-descriptions-item>
      </n-descriptions>

      <h4 class="section-title">审批历史</h4>
      <div v-if="historyLoading" class="section-loading">加载中...</div>
      <n-timeline v-else-if="history.length > 0">
        <n-timeline-item
          v-for="(item, index) in history"
          :key="item.taskId ?? index"
          :title="historyTitle(item)"
          :content="historyContent(item)"
        />
      </n-timeline>
      <n-empty v-else description="暂无审批历史" />

      <n-space v-if="showTrace" vertical :size="4" class="trace-area">
        <n-button size="small" type="primary" :disabled="traceDisabled" @click="emit('trace')">
          查看流程轨迹
        </n-button>
        <span v-if="traceDisabled" class="trace-tip">{{ traceTip || '缺少流程模型信息，无法查看轨迹' }}</span>
      </n-space>
    </div>
  </n-drawer>
</template>

<style scoped>
.detail-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px 0;
}
.detail-header h3 {
  margin: 0;
  font-size: 16px;
}
.detail-body {
  padding: 16px 20px 24px;
}
.section-title {
  margin: 20px 0 12px;
  font-size: 14px;
}
.section-loading {
  padding: 12px 0;
  color: var(--app-text-sub);
}
.trace-area {
  margin-top: 20px;
}
.trace-tip {
  color: var(--app-text-mute);
  font-size: 12px;
}
</style>
