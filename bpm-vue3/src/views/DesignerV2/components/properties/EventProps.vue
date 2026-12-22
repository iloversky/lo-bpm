<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { NButton, NCheckbox, NInput, NSelect } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { createElement, getDefinitionList, str } from './propertyUtils'

/**
 * 事件定义属性组（D-27 冷门图元补齐）：
 * 消息/信号/错误引用、定时表达式、补偿（activityRef/waitForCompletion）、条件表达式。
 */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const tick = ref(0)

const eventDefs = computed<ModdleElement[]>(() => {
  tick.value
  const raw = (props.bo.eventDefinitions as unknown) || []
  return Array.isArray(raw) ? (raw as ModdleElement[]) : []
})

const messages = computed(() => {
  tick.value
  return getDefinitionList(props.bo, 'messages')
})
const signals = computed(() => {
  tick.value
  return getDefinitionList(props.bo, 'signals')
})
const errors = computed(() => {
  tick.value
  return getDefinitionList(props.bo, 'errors')
})

const messageOptions = computed(() => messages.value.map((m) => ({ label: `${str(m.name) || str(m.id)} (${str(m.id)})`, value: str(m.id) })))
const signalOptions = computed(() => signals.value.map((s) => ({ label: `${str(s.name) || str(s.id)} (${str(s.id)})`, value: str(s.id) })))
const errorOptions = computed(() => errors.value.map((e) => ({ label: `${str(e.name) || str(e.id)} (${str(e.id)})`, value: str(e.id) })))

const TYPE_LABEL: Record<string, string> = {
  'bpmn:MessageEventDefinition': '消息事件定义',
  'bpmn:SignalEventDefinition': '信号事件定义',
  'bpmn:TimerEventDefinition': '定时事件定义',
  'bpmn:CompensateEventDefinition': '补偿事件定义',
  'bpmn:ErrorEventDefinition': '错误事件定义',
  'bpmn:ConditionalEventDefinition': '条件事件定义',
  'bpmn:CancelEventDefinition': '取消事件定义',
  'bpmn:TerminateEventDefinition': '终止事件定义',
  'bpmn:EscalationEventDefinition': '升级事件定义',
  'bpmn:LinkEventDefinition': '链接事件定义'
}

function typeLabel(def: ModdleElement): string {
  return TYPE_LABEL[str(def.$type)] || str(def.$type).replace(/^bpmn:/, '')
}

function commit(): void {
  tick.value += 1
  emit('change')
}

watch(
  () => props.bo,
  () => {
    tick.value += 1
  }
)

/* ========== 消息 / 信号 / 错误引用 ========== */
function refId(value: unknown): string {
  if (!value) return ''
  if (typeof value === 'string') return value
  const obj = value as { id?: unknown }
  return obj.id === undefined || obj.id === null ? '' : String(obj.id)
}

function setMessageRef(def: ModdleElement, id: string): void {
  const found = messages.value.find((m) => str(m.id) === id)
  def.messageRef = id && found ? found : undefined
  commit()
}

function setSignalRef(def: ModdleElement, id: string): void {
  const found = signals.value.find((s) => str(s.id) === id)
  def.signalRef = id && found ? found : undefined
  commit()
}

function setErrorRef(def: ModdleElement, id: string): void {
  const found = errors.value.find((e) => str(e.id) === id)
  def.errorRef = id && found ? found : undefined
  commit()
}

/* ========== 定时表达式 ========== */
function exprBody(value: unknown): string {
  if (!value) return ''
  if (typeof value === 'string') return value
  const obj = value as { body?: unknown }
  return obj.body === undefined || obj.body === null ? '' : String(obj.body)
}

function setTimerExpr(def: ModdleElement, key: 'timeDate' | 'timeDuration' | 'timeCycle', value: string): void {
  if (!props.moddle) return
  const text = value.trim()
  if (!text) {
    def[key] = undefined
  } else {
    def[key] = createElement(props.moddle, 'bpmn:FormalExpression', { body: text })
  }
  commit()
}

/* ========== 补偿事件 ========== */
function findFlowElement(root: unknown, id: string, depth = 0): ModdleElement | null {
  if (!root || typeof root !== 'object' || depth > 12 || !id) return null
  const obj = root as ModdleElement & { flowElements?: ModdleElement[]; processRef?: ModdleElement }
  if (str(obj.id) === id && obj.$type !== 'bpmn:Process' && obj.$type !== 'bpmn:Definitions') return obj
  const children = obj.flowElements
  if (Array.isArray(children)) {
    for (const child of children) {
      const found = findFlowElement(child, id, depth + 1)
      if (found) return found
    }
  }
  if (obj.$type === 'bpmn:Collaboration') {
    const refs = (obj as unknown as { participants?: ModdleElement[] }).participants || []
    for (const p of refs) {
      const proc = p.processRef as unknown
      if (proc) {
        const found = findFlowElement(proc, id, depth + 1)
        if (found) return found
      }
    }
  }
  return obj.$type === 'bpmn:Definitions' ? findFlowElement(obj.processRef, id, depth + 1) : null
}

function rootScope(): unknown {
  // 从当前事件找到所属 process / collaboration 的作用域
  let cur = props.bo as (ModdleElement & { $parent?: ModdleElement }) | null | undefined
  let top: unknown = cur
  for (let i = 0; i < 12 && cur; i++) {
    if (cur.$type === 'bpmn:Process' || cur.$type === 'bpmn:Collaboration') return cur
    top = cur
    cur = cur.$parent
  }
  return top
}

function setActivityRef(def: ModdleElement, id: string): void {
  const target = findFlowElement(rootScope(), id.trim())
  def.activityRef = id.trim() && target ? target : undefined
  commit()
}

function setWaitForCompletion(def: ModdleElement, checked: boolean): void {
  def.waitForCompletion = checked
  commit()
}

function waitForCompletion(def: ModdleElement): boolean {
  return def.waitForCompletion === true || def.waitForCompletion === 'true'
}

/* ========== 条件表达式 ========== */
function setConditionBody(def: ModdleElement, value: string): void {
  if (!props.moddle) return
  const text = value.trim()
  if (!text) {
    def.condition = undefined
  } else {
    def.condition = createElement(props.moddle, 'bpmn:FormalExpression', { body: text })
  }
  commit()
}

function markDirty(): void {
  emit('change')
}
</script>

<template>
  <div v-if="eventDefs.length === 0" class="prop-hint">
    当前事件未配置事件定义，可在画布上下文菜单中替换事件类型（定时/消息/信号等）。
  </div>
  <div v-for="(def, index) in eventDefs" :key="index" class="prop-item">
    <div class="prop-item__head">
      <span class="prop-item__title">{{ typeLabel(def) }}</span>
    </div>

    <!-- 消息事件 -->
    <template v-if="def.$type === 'bpmn:MessageEventDefinition'">
      <div class="prop-row">
        <span class="prop-label">消息定义（messageRef）</span>
        <n-select
          :value="refId(def.messageRef)"
          size="small"
          clearable
          :options="messageOptions"
          placeholder="选择流程级消息定义"
          @update:value="(v: string) => setMessageRef(def, v || '')"
        />
        <span v-if="messages.length === 0" class="prop-hint">暂无消息定义，请先在「流程属性 → 消息/信号/数据存储定义」中新增。</span>
      </div>
    </template>

    <!-- 信号事件 -->
    <template v-else-if="def.$type === 'bpmn:SignalEventDefinition'">
      <div class="prop-row">
        <span class="prop-label">信号定义（signalRef）</span>
        <n-select
          :value="refId(def.signalRef)"
          size="small"
          clearable
          :options="signalOptions"
          placeholder="选择流程级信号定义"
          @update:value="(v: string) => setSignalRef(def, v || '')"
        />
        <span v-if="signals.length === 0" class="prop-hint">暂无信号定义，请先在「流程属性 → 消息/信号/数据存储定义」中新增。</span>
      </div>
    </template>

    <!-- 错误事件 -->
    <template v-else-if="def.$type === 'bpmn:ErrorEventDefinition'">
      <div class="prop-row">
        <span class="prop-label">错误定义（errorRef）</span>
        <n-select
          :value="refId(def.errorRef)"
          size="small"
          clearable
          :options="errorOptions"
          placeholder="选择错误定义"
          @update:value="(v: string) => setErrorRef(def, v || '')"
        />
      </div>
    </template>

    <!-- 定时事件 -->
    <template v-else-if="def.$type === 'bpmn:TimerEventDefinition'">
      <div class="prop-row">
        <span class="prop-label">日期（timeDate）</span>
        <n-input
          :value="exprBody(def.timeDate)"
          size="small"
          placeholder="如 2026-12-31T18:00:00 或 ${dueAt}"
          @update:value="(v: string) => setTimerExpr(def, 'timeDate', v)"
        />
      </div>
      <div class="prop-row">
        <span class="prop-label">时长（timeDuration）</span>
        <n-input
          :value="exprBody(def.timeDuration)"
          size="small"
          placeholder="如 P1D 或 PT30M"
          @update:value="(v: string) => setTimerExpr(def, 'timeDuration', v)"
        />
      </div>
      <div class="prop-row">
        <span class="prop-label">周期（timeCycle）</span>
        <n-input
          :value="exprBody(def.timeCycle)"
          size="small"
          placeholder="如 R3/PT10M"
          @update:value="(v: string) => setTimerExpr(def, 'timeCycle', v)"
        />
      </div>
    </template>

    <!-- 补偿事件 -->
    <template v-else-if="def.$type === 'bpmn:CompensateEventDefinition'">
      <div class="prop-row">
        <span class="prop-label">补偿活动 ID（activityRef，留空自动匹配）</span>
        <n-input
          :value="refId(def.activityRef)"
          size="small"
          placeholder="如 Activity_1"
          @update:value="(v: string) => setActivityRef(def, v)"
        />
      </div>
      <div class="prop-row">
        <span class="prop-label">等待完成（waitForCompletion）</span>
        <n-checkbox :checked="waitForCompletion(def)" size="small" @update:checked="(v: boolean) => setWaitForCompletion(def, v)">
          补偿完成后继续
        </n-checkbox>
      </div>
    </template>

    <!-- 条件事件 -->
    <template v-else-if="def.$type === 'bpmn:ConditionalEventDefinition'">
      <div class="prop-row">
        <span class="prop-label">条件表达式</span>
        <n-input
          :value="exprBody(def.condition)"
          size="small"
          placeholder="如 ${approved == true}"
          @update:value="(v: string) => setConditionBody(def, v)"
        />
      </div>
    </template>

    <template v-else>
      <div class="prop-hint">该事件定义无可编辑扩展属性。</div>
      <n-button text size="tiny" type="primary" @click="markDirty">标记变更</n-button>
    </template>
  </div>
</template>