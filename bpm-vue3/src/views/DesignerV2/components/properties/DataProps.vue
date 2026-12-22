<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { NButton, NSelect } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { createElement, findDefinitions, getDefinitionList, nextLocalId, setDefinitionList, str } from './propertyUtils'

/**
 * 数据图元属性组（D-27 冷门图元补齐）：
 * - 数据存储引用（bpmn:DataStoreReference.dataStoreRef）
 * - 数据对象引用（bpmn:DataObjectReference.dataObjectRef）
 */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const tick = ref(0)

const isDataStore = computed(() => props.bo.$type === 'bpmn:DataStoreReference')
const isDataObject = computed(() => props.bo.$type === 'bpmn:DataObjectReference')

function refId(value: unknown): string {
  if (!value) return ''
  if (typeof value === 'string') return value
  const obj = value as { id?: unknown }
  return obj.id === undefined || obj.id === null ? '' : String(obj.id)
}

const dataStores = computed(() => {
  tick.value
  return getDefinitionList(props.bo, 'dataStores')
})

const dataStoreOptions = computed(() =>
  dataStores.value.map((item) => ({
    label: `${str(item.name) || str(item.id)} (${str(item.id)})`,
    value: str(item.id)
  }))
)

function findProcess(bo: ModdleElement): ModdleElement | null {
  let cur = bo as (ModdleElement & { $parent?: ModdleElement }) | null | undefined
  for (let i = 0; i < 8 && cur; i++) {
    if (cur.$type === 'bpmn:Process') return cur
    cur = cur.$parent
  }
  return null
}

const dataObjects = computed(() => {
  tick.value
  const process = findProcess(props.bo)
  const flows = process && Array.isArray(process.flowElements) ? (process.flowElements as ModdleElement[]) : []
  return flows.filter((el) => el.$type === 'bpmn:DataObject')
})

const dataObjectOptions = computed(() =>
  dataObjects.value.map((item) => ({
    label: `${str(item.name) || str(item.id)} (${str(item.id)})`,
    value: str(item.id)
  }))
)

watch(
  () => props.bo,
  () => {
    tick.value += 1
  }
)

function commit(): void {
  tick.value += 1
  emit('change')
}

function setDataStoreRef(id: string): void {
  const found = dataStores.value.find((item) => str(item.id) === id)
  props.bo.dataStoreRef = id && found ? found : undefined
  commit()
}

function createDataStore(): void {
  if (!props.moddle) return
  const defs = findDefinitions(props.bo)
  if (!defs) return
  const existing = getDefinitionList(props.bo, 'dataStores')
  const newDef = createElement(props.moddle, 'bpmn:DataStore', {
    id: nextLocalId('DataStore', existing),
    name: '数据存储'
  })
  const list = [...getDefinitionList(props.bo, 'dataStores'), newDef]
  setDefinitionList(props.bo, 'dataStores', list)
  props.bo.dataStoreRef = newDef
  commit()
}

function setDataObjectRef(id: string): void {
  const found = dataObjects.value.find((item) => str(item.id) === id)
  props.bo.dataObjectRef = id && found ? found : undefined
  commit()
}

function createDataObject(): void {
  if (!props.moddle) return
  const process = findProcess(props.bo)
  if (!process) return
  const flows = Array.isArray(process.flowElements) ? (process.flowElements as ModdleElement[]) : []
  const newDef = createElement(props.moddle, 'bpmn:DataObject', {
    id: nextLocalId('DataObject', dataObjects.value),
    name: '数据对象'
  })
  flows.push(newDef)
  process.flowElements = flows
  props.bo.dataObjectRef = newDef
  commit()
}
</script>

<template>
  <template v-if="isDataStore">
    <div class="prop-row">
      <span class="prop-label">数据存储引用（dataStoreRef）</span>
      <n-select
        :value="refId(bo.dataStoreRef)"
        size="small"
        clearable
        :options="dataStoreOptions"
        placeholder="选择数据存储定义"
        @update:value="(v: string) => setDataStoreRef(v || '')"
      />
      <n-button v-if="dataStoreOptions.length === 0" text size="tiny" type="primary" @click="createDataStore">
        + 新建数据存储定义并引用
      </n-button>
    </div>
  </template>
  <template v-else-if="isDataObject">
    <div class="prop-row">
      <span class="prop-label">数据对象引用（dataObjectRef）</span>
      <n-select
        :value="refId(bo.dataObjectRef)"
        size="small"
        clearable
        :options="dataObjectOptions"
        placeholder="选择数据对象定义"
        @update:value="(v: string) => setDataObjectRef(v || '')"
      />
      <n-button v-if="dataObjectOptions.length === 0" text size="tiny" type="primary" @click="createDataObject">
        + 新建数据对象定义并引用
      </n-button>
    </div>
  </template>
</template>