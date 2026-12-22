<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { NButton, NInput } from 'naive-ui'
import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'
import { getExtensionElements, replaceExtensionElements } from '@/utils/bpmn/extension'
import { str } from './propertyUtils'

/** 调用活动组（D-16）：calledElement + in/out 参数映射 */
const props = defineProps<{ bo: ModdleElement; moddle?: ModdleLike | null }>()
const emit = defineEmits<{ (e: 'change'): void }>()

interface IoDraft {
  source: string
  sourceExpression: string
  target: string
}

const calledElement = ref(str(props.bo.calledElement))
const inList = reactive<IoDraft[]>([])
const outList = reactive<IoDraft[]>([])

function readList(kind: 'In' | 'Out'): IoDraft[] {
  return getExtensionElements(props.bo, kind).map((el) => ({
    source: str(el.source),
    sourceExpression: str(el.sourceExpression),
    target: str(el.target)
  }))
}

function loadFromBo(): void {
  calledElement.value = str(props.bo.calledElement)
  inList.splice(0, inList.length, ...readList('In'))
  outList.splice(0, outList.length, ...readList('Out'))
}
loadFromBo()
watch(() => props.bo, loadFromBo)

function commitCalledElement(): void {
  props.bo.calledElement = calledElement.value.trim()
  emit('change')
}

function commitList(kind: 'In' | 'Out'): void {
  if (!props.moddle) return
  const list = kind === 'In' ? inList : outList
  const propsList = list
    .filter((item) => item.source.trim() || item.sourceExpression.trim() || item.target.trim())
    .map((item) => {
      const entry: Record<string, unknown> = {}
      if (item.source.trim()) entry.source = item.source.trim()
      if (item.sourceExpression.trim()) entry.sourceExpression = item.sourceExpression.trim()
      if (item.target.trim()) entry.target = item.target.trim()
      return entry
    })
  replaceExtensionElements(props.bo, kind, propsList, props.moddle)
  emit('change')
}
</script>

<template>
  <div class="prop-row">
    <span class="prop-label">被调用流程（calledElement）</span>
    <n-input v-model:value="calledElement" size="small" placeholder="流程定义 key" @update:value="commitCalledElement" />
  </div>
  <div class="prop-row">
    <span class="prop-label">输入参数（in）</span>
    <div v-if="!props.moddle" class="prop-hint">画布尚未就绪</div>
    <div v-else class="prop-list">
      <div v-for="(item, index) in inList" :key="index" class="prop-list__col">
        <div class="prop-list__row">
          <span class="prop-mini">源</span>
          <n-input v-model:value="item.source" size="small" placeholder="源变量/表达式" @update:value="commitList('In')" />
          <span class="prop-mini">→ 目标</span>
          <n-input v-model:value="item.target" size="small" placeholder="目标变量" @update:value="commitList('In')" />
          <n-button text size="tiny" type="error" @click="inList.splice(index, 1); commitList('In')">删</n-button>
        </div>
        <n-input v-model:value="item.sourceExpression" size="small" placeholder="或源表达式，如 ${orderId}" @update:value="commitList('In')" />
      </div>
      <n-button text size="tiny" type="primary" @click="inList.push({ source: '', sourceExpression: '', target: '' }); commitList('In')">
        + 添加输入参数
      </n-button>
    </div>
  </div>
  <div class="prop-row">
    <span class="prop-label">输出参数（out）</span>
    <div v-if="props.moddle" class="prop-list">
      <div v-for="(item, index) in outList" :key="index" class="prop-list__col">
        <div class="prop-list__row">
          <span class="prop-mini">源</span>
          <n-input v-model:value="item.source" size="small" placeholder="源变量/表达式" @update:value="commitList('Out')" />
          <span class="prop-mini">→ 目标</span>
          <n-input v-model:value="item.target" size="small" placeholder="目标变量" @update:value="commitList('Out')" />
          <n-button text size="tiny" type="error" @click="outList.splice(index, 1); commitList('Out')">删</n-button>
        </div>
        <n-input v-model:value="item.sourceExpression" size="small" placeholder="或源表达式" @update:value="commitList('Out')" />
      </div>
      <n-button text size="tiny" type="primary" @click="outList.push({ source: '', sourceExpression: '', target: '' }); commitList('Out')">
        + 添加输出参数
      </n-button>
    </div>
  </div>
</template>