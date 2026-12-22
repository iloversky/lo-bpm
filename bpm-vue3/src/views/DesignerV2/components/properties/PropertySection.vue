<script setup lang="ts">
import { ref } from 'vue'

/** 属性分组折叠容器（D-11 属性面板框架） */
const props = withDefaults(
  defineProps<{
    title: string
    defaultOpen?: boolean
  }>(),
  { defaultOpen: true }
)

const open = ref(props.defaultOpen)
</script>

<template>
  <section class="prop-section">
    <button
      type="button"
      class="prop-section__header"
      :aria-expanded="open"
      @click="open = !open"
    >
      <span class="prop-section__chevron" :class="{ 'prop-section__chevron--open': open }">▸</span>
      <span>{{ props.title }}</span>
    </button>
    <div v-show="open" class="prop-section__body">
      <slot />
    </div>
  </section>
</template>

<style scoped>
.prop-section {
  border-bottom: 1px solid var(--app-border, rgba(148, 163, 184, 0.18));
  padding-bottom: 8px;
  margin-bottom: 8px;
}

.prop-section__header {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 4px;
  border: none;
  background: transparent;
  color: var(--app-text, #e2e8f0);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  text-align: left;
}

.prop-section__chevron {
  display: inline-block;
  font-size: 10px;
  color: var(--app-text-secondary, #94a3b8);
  transition: transform 0.15s ease;
}

.prop-section__chevron--open {
  transform: rotate(90deg);
}

.prop-section__body {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 4px 2px 2px;
}
</style>