<script setup lang="ts">
import { reactive, watch } from 'vue'
import { NButton, NInput, NSelect } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { getExtensionElements, replaceExtensionElements } from '@/utils/bpmn/extension'
import { engineTypeName } from '@/utils/bpmn/engine'
import { createElement, str } from './propertyUtils'

/** 监听器组（D-15）：执行/任务/事件监听器列表 + fields 嵌套 */
const props = defineProps<{
  bo: ModdleElement
  moddle?: ModdleLike | null
  showTaskListener?: boolean
  showEventListener?: boolean
}>()
const emit = defineEmits<{ (e: 'change'): void }>()

type ListenerKind = 'ExecutionListener' | 'TaskListener' | 'EventListener'
type ImplKind = 'class' | 'expression' | 'delegateExpression'

interface FieldDraft {
  name: string
  kind: 'stringValue' | 'expression'
  value: string
}

interface ListenerDraft {
  event: string
  events: string
  entityType: string
  impl: ImplKind
  implValue: string
  fields: FieldDraft[]
}

const implOptions = [
  { label: 'Java 类（class）', value: 'class' },
  { label: '表达式（expression）', value: 'expression' },
  { label: '委托表达式（delegateExpression）', value: 'delegateExpression' }
]

const drafts = reactive<Record<ListenerKind, ListenerDraft[]>>({
  ExecutionListener: [],
  TaskListener: [],
  EventListener: []
})

function readFields(raw: unknown): FieldDraft[] {
  const fields = Array.isArray(raw) ? (raw as ModdleElement[]) : []
  return fields.map((f) => {
    if (f.stringValue !== undefined && str(f.stringValue) !== '') {
      return { name: str(f.name), kind: 'stringValue', value: str(f.stringValue) }
    }
    if (f.expression !== undefined && str(f.expression) !== '') {
      return { name: str(f.name), kind: 'expression', value: str(f.expression) }
    }
    if (f.string !== undefined && str(f.string) !== '') {
      return { name: str(f.name), kind: 'stringValue', value: str(f.string) }
    }
    if (f.expr !== undefined && str(f.expr) !== '') {
      return { name: str(f.name), kind: 'expression', value: str(f.expr) }
    }
    return { name: str(f.name), kind: 'stringValue', value: '' }
  })
}

function loadFromBo(): void {
  const kinds: ListenerKind[] = ['ExecutionListener', 'TaskListener', 'EventListener']
  for (const kind of kinds) {
    const list = getExtensionElements(props.bo, kind).map((el) => {
      let impl: ImplKind = 'class'
      let implValue = str(el.class)
      if (!implValue && str(el.expression)) {
        impl = 'expression'
        implValue = str(el.expression)
      } else if (!implValue && str(el.delegateExpression)) {
        impl = 'delegateExpression'
        implValue = str(el.delegateExpression)
      }
      return {
        event: str(el.event),
        events: str(el.events),
        entityType: str(el.entityType),
        impl,
        implValue,
        fields: readFields(el.fields)
      }
    })
    drafts[kind] = list
  }
}
loadFromBo()
watch(() => props.bo, loadFromBo)

function commit(kind: ListenerKind): void {
  if (!props.moddle) return
  const propsList = drafts[kind].map((item) => {
    const entry: Record<string, unknown> = {}
    if (kind === 'EventListener') {
      if (item.events.trim()) entry.events = item.events.trim()
      if (item.entityType.trim()) entry.entityType = item.entityType.trim()
    } else if (item.event.trim()) {
      entry.event = item.event.trim()
    }
    const value = item.implValue.trim()
    if (value) {
      entry[item.impl] = value
    }
    if (item.fields.length > 0) {
      entry.fields = item.fields
        .filter((f) => f.name.trim() || f.value.trim())
        .map((f) =>
          createElement(
            props.moddle,
            engineTypeName('Field'),
            f.kind === 'expression'
              ? { name: f.name.trim(), expression: f.value }
              : { name: f.name.trim(), stringValue: f.value }
          )
        )
    }
    return entry
  })
  replaceExtensionElements(props.bo, kind, propsList, props.moddle)
  emit('change')
}

function addListener(kind: ListenerKind): void {
  drafts[kind].push({
    event: kind === 'TaskListener' ? 'create' : kind === 'ExecutionListener' ? 'start' : '',
    events: '',
    entityType: '',
    impl: 'class',
    implValue: '',
    fields: []
  })
  commit(kind)
}

function removeListener(kind: ListenerKind, index: number): void {
  drafts[kind].splice(index, 1)
  commit(kind)
}

function addField(kind: ListenerKind, index: number): void {
  drafts[kind][index].fields.push({ name: '', kind: 'stringValue', value: '' })
  commit(kind)
}

function removeField(kind: ListenerKind, index: number, fieldIndex: number): void {
  drafts[kind][index].fields.splice(fieldIndex, 1)
  commit(kind)
}

function kindLabel(kind: ListenerKind): string {
  if (kind === 'TaskListener') return '任务监听器'
  if (kind === 'EventListener') return '事件监听器'
  return '执行监听器'
}
</script>

<template>
  <template v-for="kind in (['ExecutionListener', 'TaskListener', 'EventListener'] as ListenerKind[])" :key="kind">
    <template v-if="kind === 'ExecutionListener' || (kind === 'TaskListener' && props.showTaskListener) || (kind === 'EventListener' && props.showEventListener)">
      <div class="prop-subtitle">{{ kindLabel(kind) }}（{{ drafts[kind].length }}）</div>
      <div v-if="!props.moddle" class="prop-hint">画布尚未就绪</div>
      <template v-else>
        <div v-for="(item, index) in drafts[kind]" :key="index" class="prop-item">
          <div class="prop-item__head">
            <span class="prop-item__title">{{ kindLabel(kind) }} {{ index + 1 }}</span>
            <n-button text size="tiny" type="error" @click="removeListener(kind, index)">删除</n-button>
          </div>
          <template v-if="kind === 'EventListener'">
            <div class="prop-row">
              <span class="prop-label">事件（events）</span>
              <n-input
                v-model:value="item.events"
                size="small"
                placeholder="如 start,end（见 Activiti 事件常量）"
                @update:value="commit(kind)"
              />
            </div>
            <div class="prop-row">
              <span class="prop-label">实体类型（entityType）</span>
              <n-input v-model:value="item.entityType" size="small" placeholder="选填，如 task/execution" @update:value="commit(kind)" />
            </div>
          </template>
          <div v-else class="prop-row">
            <span class="prop-label">事件（event）</span>
            <n-input v-model:value="item.event" size="small" placeholder="如 create / assignment / start / end" @update:value="commit(kind)" />
          </div>
          <div class="prop-row">
            <span class="prop-label">实现方式</span>
            <n-select v-model:value="item.impl" size="small" :options="implOptions" @update:value="commit(kind)" />
          </div>
          <div class="prop-row">
            <span class="prop-label">实现内容</span>
            <n-input
              v-model:value="item.implValue"
              size="small"
              :placeholder="item.impl === 'class' ? 'com.example.MyListener' : '${myListenerBean}'"
              @update:value="commit(kind)"
            />
          </div>
          <div class="prop-row">
            <span class="prop-label">字段（fields）</span>
            <div class="prop-list">
              <div v-for="(f, fi) in item.fields" :key="fi" class="prop-list__col">
                <div class="prop-list__row">
                  <n-input v-model:value="f.name" size="small" placeholder="字段名" @update:value="commit(kind)" />
                  <n-select
                    v-model:value="f.kind"
                    size="small"
                    style="width: 110px"
                    :options="[
                      { label: '字符串', value: 'stringValue' },
                      { label: '表达式', value: 'expression' }
                    ]"
                    @update:value="commit(kind)"
                  />
                  <n-button text size="tiny" type="error" @click="removeField(kind, index, fi)">删</n-button>
                </div>
                <n-input v-model:value="f.value" size="small" placeholder="字段值" @update:value="commit(kind)" />
              </div>
              <n-button text size="tiny" type="primary" @click="addField(kind, index)">+ 添加字段</n-button>
            </div>
          </div>
        </div>
        <n-button size="tiny" type="primary" secondary @click="addListener(kind)">+ 添加{{ kindLabel(kind) }}</n-button>
      </template>
    </template>
  </template>
</template>