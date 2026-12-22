<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { NButton, NInput } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { createElement, findDefinitions, getDefinitionList, nextLocalId, setDefinitionList, str } from './propertyUtils'

/**
 * 流程级根定义列表（D-27 冷门图元补齐）：
 * 消息定义（bpmn:Message）、信号定义（bpmn:Signal）、数据存储（bpmn:DataStore）、错误定义（bpmn:Error）。
 * 供消息/信号/错误事件定义与数据存储引用选择。
 */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

interface DefCategory {
  key: 'messages' | 'signals' | 'dataStores' | 'errors'
  label: string
  type: string
  idPrefix: string
}

const CATEGORIES: DefCategory[] = [
  { key: 'messages', label: '消息定义', type: 'bpmn:Message', idPrefix: 'Message' },
  { key: 'signals', label: '信号定义', type: 'bpmn:Signal', idPrefix: 'Signal' },
  { key: 'dataStores', label: '数据存储', type: 'bpmn:DataStore', idPrefix: 'DataStore' },
  { key: 'errors', label: '错误定义', type: 'bpmn:Error', idPrefix: 'Error' }
]

const tick = ref(0)

watch(
  () => props.bo,
  () => {
    tick.value += 1
  }
)

const definitions = computed<ModdleElement | null>(() => {
  tick.value
  return findDefinitions(props.bo)
})

function listOf(key: DefCategory['key']): ModdleElement[] {
  tick.value
  return getDefinitionList(props.bo, key)
}

function commit(): void {
  tick.value += 1
  emit('change')
}

function setList(key: DefCategory['key'], list: ModdleElement[]): void {
  setDefinitionList(props.bo, key, list)
}

function addItem(category: DefCategory): void {
  const defs = definitions.value
  if (!defs || !props.moddle) return
  const list = [...listOf(category.key)]
  list.push(
    createElement(props.moddle, category.type, {
      id: nextLocalId(category.idPrefix, list),
      name: ''
    })
  )
  setList(category.key, list)
  commit()
}

function removeItem(category: DefCategory, index: number): void {
  const list = [...listOf(category.key)]
  list.splice(index, 1)
  setList(category.key, list)
  commit()
}

function updateField(category: DefCategory, index: number, field: 'id' | 'name', value: string): void {
  const list = listOf(category.key)
  const item = list[index]
  if (!item) return
  item[field] = value
  commit()
}
</script>

<template>
  <div v-if="!definitions" class="prop-hint">画布尚未就绪或未找到流程根定义（Definitions）。</div>
  <template v-else>
    <div v-for="category in CATEGORIES" :key="category.key" class="prop-list__col">
      <div class="prop-item__head">
        <span class="prop-item__title">{{ category.label }}（{{ listOf(category.key).length }}）</span>
        <n-button text size="tiny" type="primary" @click="addItem(category)">+ 添加</n-button>
      </div>
      <div v-if="listOf(category.key).length === 0" class="prop-hint">暂无{{ category.label }}</div>
      <div v-for="(item, index) in listOf(category.key)" :key="index" class="prop-item">
        <div class="prop-list__row">
          <n-input
            :value="str(item.id)"
            size="small"
            placeholder="ID，如 Message_1"
            @update:value="(v: string) => updateField(category, index, 'id', v)"
          />
          <n-input
            :value="str(item.name)"
            size="small"
            placeholder="名称"
            @update:value="(v: string) => updateField(category, index, 'name', v)"
          />
          <n-button text size="tiny" type="error" @click="removeItem(category, index)">删除</n-button>
        </div>
      </div>
    </div>
  </template>
</template>