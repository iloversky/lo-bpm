<script setup lang="ts">
import { reactive } from 'vue'
import { TOOLBOX_GROUPS, type ToolboxItem } from '../bpmn/toolbox'

/**
 * 新版设计器组件工具箱（中文 + 分组折叠）。
 *
 * <p>点击分组标题展开/收起；点击组件条目后由宿主调用 bpmn-js create.start，
 * 再在画布上点击落点。默认只展开事件/任务/网关三组，避免一次展示太多组件。</p>
 */
const props = defineProps<{
  disabled?: boolean
}>()

const emit = defineEmits<{
  (e: 'select', payload: { item: ToolboxItem; event: MouseEvent }): void
}>()

const openState = reactive<Record<string, boolean>>(
  Object.fromEntries(TOOLBOX_GROUPS.map((group) => [group.id, group.defaultOpen]))
)

function toggle(groupId: string): void {
  openState[groupId] = !openState[groupId]
}

function onItemClick(item: ToolboxItem, event: MouseEvent): void {
  if (props.disabled) return
  emit('select', { item, event })
}
</script>

<template>
  <aside class="designer-toolbox">
    <div class="designer-toolbox__header">组件</div>
    <div class="designer-toolbox__hint">点击组件后在画布落点</div>
    <div v-for="group in TOOLBOX_GROUPS" :key="group.id" class="designer-toolbox__group">
      <button
        type="button"
        class="designer-toolbox__group-header"
        :data-toolbox-group="group.id"
        :aria-expanded="openState[group.id]"
        @click="toggle(group.id)"
      >
        <span
          class="designer-toolbox__chevron"
          :class="{ 'designer-toolbox__chevron--open': openState[group.id] }"
          aria-hidden="true"
        >
          ▸
        </span>
        <span class="designer-toolbox__group-label">{{ group.label }}</span>
        <span class="designer-toolbox__count">{{ group.items.length }}</span>
      </button>
      <div v-show="openState[group.id]" class="designer-toolbox__items">
        <button
          v-for="item in group.items"
          :key="item.id"
          type="button"
          class="designer-toolbox__item"
          :data-toolbox-item="item.id"
          :title="item.label"
          :disabled="props.disabled"
          @click="onItemClick(item, $event)"
        >
          <span class="designer-toolbox__icon" :class="item.className" aria-hidden="true" />
          <span class="designer-toolbox__label">{{ item.label }}</span>
        </button>
      </div>
    </div>
  </aside>
</template>

<style scoped>
.designer-toolbox {
  width: 178px;
  flex-shrink: 0;
  border-radius: 12px;
  border: 1px solid var(--app-border, rgba(148, 163, 184, 0.2));
  background: rgba(15, 23, 42, 0.55);
  padding: 12px 10px;
  overflow-y: auto;
}

.designer-toolbox__header {
  font-size: 14px;
  font-weight: 600;
  color: var(--app-text, #e2e8f0);
  padding: 0 4px 6px;
}

.designer-toolbox__hint {
  font-size: 11px;
  line-height: 1.5;
  color: var(--app-text-secondary, #94a3b8);
  padding: 0 4px 10px;
  border-bottom: 1px solid var(--app-border, rgba(148, 163, 184, 0.2));
  margin-bottom: 8px;
}

.designer-toolbox__group + .designer-toolbox__group {
  margin-top: 6px;
}

.designer-toolbox__group-header {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 6px;
  border: none;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.04);
  color: var(--app-text, #e2e8f0);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  text-align: left;
}

.designer-toolbox__group-header:hover {
  background: rgba(99, 102, 241, 0.16);
}

.designer-toolbox__chevron {
  display: inline-block;
  font-size: 10px;
  color: var(--app-text-secondary, #94a3b8);
  transition: transform 0.15s ease;
}

.designer-toolbox__chevron--open {
  transform: rotate(90deg);
}

.designer-toolbox__group-label {
  flex: 1;
}

.designer-toolbox__count {
  font-size: 11px;
  font-weight: 400;
  color: var(--app-text-mute, #64748b);
}

.designer-toolbox__items {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 6px 0 2px;
}

.designer-toolbox__item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 5px 8px;
  border: 1px solid transparent;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.025);
  color: var(--app-text, #e2e8f0);
  font-size: 12px;
  cursor: pointer;
  text-align: left;
}

.designer-toolbox__item:hover:not(:disabled) {
  background: rgba(99, 102, 241, 0.18);
  border-color: rgba(99, 102, 241, 0.45);
}

.designer-toolbox__item:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.designer-toolbox__icon {
  font-size: 16px;
  line-height: 1;
  flex-shrink: 0;
}

.designer-toolbox__label {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
</style>