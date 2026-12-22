<script setup lang="ts">
import { onMounted, onUnmounted } from 'vue'
import { useMessage } from 'naive-ui'
import { setErrorNotifier, clearErrorNotifier } from '@/utils/errorNotifier'
import { showError } from '@/utils/feedback'

// useMessage 必须在 NMessageProvider 的后代中调用；本组件挂载后把 NMessage 实例
// 注入给请求层的错误分发器，使主题继承 NConfigProvider、全应用共用单一消息实例。
const message = useMessage()

onMounted(() => {
  setErrorNotifier((error) => {
    showError(message, error.message)
  })
})

onUnmounted(() => {
  clearErrorNotifier()
})
</script>

<template>
  <!-- 纯桥接组件，不渲染可见内容 -->
  <span v-show="false" />
</template>
