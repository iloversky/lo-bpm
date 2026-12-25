<script setup lang="ts">
import { computed } from 'vue'
import { NConfigProvider, NMessageProvider, darkTheme, lightTheme, dateZhCN, zhCN } from 'naive-ui'
import MessageBridge from './components/MessageBridge.vue'
import { darkThemeOverrides } from './theme/dark'
import { lightThemeOverrides } from './theme/light'
import { useTheme } from './theme/useTheme'

/**
 * 全站唯一主题入口：跟随系统 / 亮色 / 深色。
 *
 * - 深色：U-20 深色玻璃拟态（主题 1），与既有视觉一致；
 * - 亮色：Clean White + 蓝主色（主题 2），NConfigProvider 切换 lightTheme，
 *   根节点 html[data-theme="light"] 提供对应的 --app-* 语义变量。
 */
const theme = useTheme()
const naiveTheme = computed(() => (theme.isDark.value ? darkTheme : lightTheme))
const naiveThemeOverrides = computed(() =>
  theme.isDark.value ? darkThemeOverrides : lightThemeOverrides
)
</script>

<template>
  <n-config-provider
    :theme="naiveTheme"
    :theme-overrides="naiveThemeOverrides"
    :locale="zhCN"
    :date-locale="dateZhCN"
  >
    <n-message-provider :keep-alive-on-hover="true">
      <!-- 桥接组件：把 NMessage 实例注入请求层，统一展示错误提示（T-10） -->
      <message-bridge />
      <router-view />
    </n-message-provider>
  </n-config-provider>
</template>

<style>
/* 全局语义变量：默认/深色（主题 1，U-20 深色玻璃拟态） */
:root,
:root[data-theme="dark"] {
  --app-bg: #070b18;
  --app-bg-2: #0d1326;
  --app-card: rgba(255, 255, 255, 0.045);
  --app-card-hover: rgba(255, 255, 255, 0.07);
  --app-item: rgba(255, 255, 255, 0.03);
  --app-border: rgba(255, 255, 255, 0.09);
  --app-border-hover: rgba(99, 102, 241, 0.4);
  --app-text: #e8ecf7;
  --app-text-sub: #93a0bd;
  --app-text-mute: #64728f;
  --app-indigo: #6366f1;
  --app-violet: #8b5cf6;
  --app-cyan: #22d3ee;
  --app-green: #10b981;
  --app-amber: #f59e0b;
  --app-red: #ef4444;
  --app-blue: #3b82f6;
  --app-radius: 18px;
  --app-radius-sm: 14px;
  --app-sider-bg: rgba(13, 19, 38, 0.72);
  --app-header-bg: rgba(7, 11, 24, 0.72);
  --app-brand-shadow: 0 6px 18px rgba(99, 102, 241, 0.4);
}

/* 亮色主题（主题 2）：Clean White + 蓝主色，参考 Camunda Web Modeler / Carbon */
:root[data-theme="light"] {
  color-scheme: light;
  --app-bg: #f8fafc;
  --app-bg-2: #ffffff;
  --app-card: #ffffff;
  --app-card-hover: #f1f5f9;
  --app-item: #f8fafc;
  --app-border: #e2e8f0;
  --app-border-hover: #93c5fd;
  --app-text: #0f172a;
  --app-text-sub: #475569;
  --app-text-secondary: #475569;
  --app-text-mute: #64748b;
  --app-indigo: #2563eb;
  --app-violet: #7c3aed;
  --app-cyan: #0284c7;
  --app-green: #059669;
  --app-amber: #d97706;
  --app-red: #dc2626;
  --app-blue: #2563eb;
  --app-radius: 18px;
  --app-radius-sm: 14px;
  --app-sider-bg: #ffffff;
  --app-header-bg: rgba(255, 255, 255, 0.92);
  --app-brand-shadow: 0 6px 16px rgba(37, 99, 235, 0.22);
}

:root[data-theme="dark"] {
  color-scheme: dark;
}

html,
body,
#app {
  height: 100%;
  margin: 0;
}

html {
  background: var(--app-bg);
}

body {
  background: var(--app-bg);
  color: var(--app-text);
  font-family: "Noto Sans SC", -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei",
    sans-serif;
  overflow-x: hidden;
}

/* 双光斑背景：深色为靛蓝/青色光斑；亮色降为极淡蓝紫光晕，保持 Clean White 干净感 */
.app-bg-glow {
  position: fixed;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  overflow: hidden;
}

.app-bg-glow::before {
  content: "";
  position: absolute;
  width: 680px;
  height: 680px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(99, 102, 241, 0.22), transparent 65%);
  top: -220px;
  left: -120px;
  filter: blur(20px);
}

.app-bg-glow::after {
  content: "";
  position: absolute;
  width: 620px;
  height: 620px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(34, 211, 238, 0.14), transparent 65%);
  bottom: -200px;
  right: -100px;
  filter: blur(20px);
}

:root[data-theme="light"] .app-bg-glow::before {
  background: radial-gradient(circle, rgba(37, 99, 235, 0.1), transparent 65%);
}

:root[data-theme="light"] .app-bg-glow::after {
  background: radial-gradient(circle, rgba(124, 58, 237, 0.07), transparent 65%);
}
</style>