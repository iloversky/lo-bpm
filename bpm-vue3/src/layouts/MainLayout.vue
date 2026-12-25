<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  NButton,
  NBreadcrumb,
  NBreadcrumbItem,
  NDropdown,
  NLayout,
  NLayoutContent,
  NLayoutHeader,
  NLayoutSider,
  NMenu,
  type DropdownOption,
  type MenuOption
} from 'naive-ui'
import { useAuthStore } from '@/stores/auth'
import { themePreferenceLabel, useTheme, type ThemePreference } from '@/theme/useTheme'
import {
  MENU_ITEMS,
  NAV_PATH,
  ROUTE_NAME,
  flattenMenuItems,
  type MenuItem
} from '@/router/navigation'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const theme = useTheme()

/** 顶栏主题文案：当前偏好 + 生效主题，方便用户确认系统跟随结果 */
const themeButtonLabel = computed(() => {
  if (theme.preference.value === 'system') {
    return `主题：跟随系统（${theme.isDark.value ? '深色' : '亮色'}）`
  }
  return `主题：${theme.isDark.value ? '深色' : '亮色'}`
})

const themeButtonTitle = computed(
  () => `当前显示：${theme.isDark.value ? '深色' : '亮色'}（${themePreferenceLabel(theme.preference.value, theme.systemTheme.value)}）`
)

const themeOptions = computed<DropdownOption[]>(() => [
  { label: `跟随系统（${theme.systemTheme.value === 'dark' ? '深色' : '亮色'}）`, key: 'system' },
  { label: '亮色', key: 'light' },
  { label: '深色', key: 'dark' }
])

function handleThemeSelect(key: string | number): void {
  if (key === 'system' || key === 'light' || key === 'dark') {
    theme.setPreference(key as ThemePreference)
  }
}

/** 菜单叶子项（可跳转），供激活态、面包屑与点击跳转查找 */
const leafMenuItems = computed<MenuItem[]>(() => flattenMenuItems())
/** 二级菜单分组默认收起，由用户点击展开 */
const defaultExpandedKeys: string[] = []

/** 递归将菜单常量映射为 NMenu 选项（分组带 children），避免散落魔法字符串 */
function toMenuOptions(items: readonly MenuItem[]): MenuOption[] {
  return items.map((item) => ({
    label: item.label,
    key: item.key,
    ...(item.children?.length ? { children: toMenuOptions(item.children) } : {})
  }))
}

const menuOptions = computed<MenuOption[]>(() => toMenuOptions(MENU_ITEMS))

/** 当前激活菜单项：命中路由 name，否则（如首页重定向）回退到路径匹配 */
const activeKey = computed<string>(() => {
  const byName = leafMenuItems.value.find((item) => item.key === route.name)
  if (byName) return byName.key
  return leafMenuItems.value.find((item) => item.path === route.path)?.key ?? ROUTE_NAME.HOME
})

/** 面包屑：固定工作台 + 当前路由标题（任务中心二级菜单显示其二级标题） */
const currentTitle = computed<string>(() => {
  const item = leafMenuItems.value.find((entry) => entry.key === activeKey.value)
  return item?.label ?? '工作台'
})

function handleMenuSelect(key: string): void {
  const item = leafMenuItems.value.find((entry) => entry.key === key)
  if (item?.path && item.path !== route.path) {
    void router.push({ path: item.path })
  }
}

async function handleLogout(): Promise<void> {
  await auth.logout()
  await router.push({ path: NAV_PATH.LOGIN })
}
</script>

<template>
  <n-layout class="main-layout" has-sider>
    <!-- 全局光斑背景层（U-20）：深色玻璃拟态的纵深来源 -->
    <div class="app-bg-glow" aria-hidden="true" />

    <n-layout-sider
      :width="220"
      collapse-mode="width"
      :collapsed-width="64"
      :native-scrollbar="false"
      bordered
      class="app-sider"
    >
      <div class="brand">
        <span class="brand-mark" aria-hidden="true" />
        <span class="brand-name">BPM<em>WorkFlow</em></span>
      </div>
      <n-menu
        :value="activeKey"
        :options="menuOptions"
        :default-expanded-keys="defaultExpandedKeys"
        @update:value="handleMenuSelect"
      />
    </n-layout-sider>

    <n-layout class="app-main">
      <n-layout-header class="header" bordered>
        <span class="header-title">WorkFlow 流程管理</span>
        <span class="header-right">
          <n-dropdown
            :options="themeOptions"
            trigger="click"
            placement="bottom-end"
            @select="handleThemeSelect"
          >
            <n-button size="small" quaternary :title="themeButtonTitle" data-theme-switch>
              {{ themeButtonLabel }}
            </n-button>
          </n-dropdown>
          <span v-if="auth.username" class="username">{{ auth.username }}</span>
          <n-button size="small" quaternary @click="handleLogout">退出登录</n-button>
        </span>
      </n-layout-header>

      <n-layout-content class="content" :native-scrollbar="false">
        <n-breadcrumb class="breadcrumb">
          <n-breadcrumb-item>
            <router-link :to="{ path: NAV_PATH.HOME }">工作台</router-link>
          </n-breadcrumb-item>
          <n-breadcrumb-item v-if="activeKey !== ROUTE_NAME.HOME">
            {{ currentTitle }}
          </n-breadcrumb-item>
        </n-breadcrumb>
        <div class="page-body">
          <router-view />
        </div>
      </n-layout-content>
    </n-layout>
  </n-layout>
</template>

<style scoped>
.main-layout {
  height: 100vh;
  background: transparent;
}

/* 侧栏玻璃质感（U-20；亮色由 --app-sider-bg 切换为纯白） */
.app-sider {
  background: var(--app-sider-bg, rgba(13, 19, 38, 0.72)) !important;
  backdrop-filter: blur(18px);
  border-right: 1px solid var(--app-border) !important;
}

.brand {
  height: 60px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding-left: 18px;
  font-size: 16px;
  font-weight: 500;
  border-bottom: 1px solid var(--app-border);
  white-space: nowrap;
  overflow: hidden;
}

/* 品牌渐变方块，与参考稿一致 */
.brand-mark {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  flex-shrink: 0;
  background: linear-gradient(135deg, var(--app-indigo), var(--app-cyan));
  box-shadow: var(--app-brand-shadow, 0 6px 18px rgba(99, 102, 241, 0.4));
}

.brand-name {
  color: var(--app-text);
  letter-spacing: 0.3px;
}

.brand-name em {
  font-style: normal;
  background: linear-gradient(90deg, var(--app-indigo), var(--app-cyan));
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.app-main {
  background: transparent;
}

.header {
  height: 60px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  background: var(--app-header-bg, rgba(7, 11, 24, 0.72)) !important;
  backdrop-filter: blur(18px);
  border-bottom: 1px solid var(--app-border) !important;
}

.header-title {
  font-size: 16px;
  font-weight: 500;
  color: var(--app-text);
}

.header-right {
  display: flex;
  align-items: center;
  gap: 16px;
}

.username {
  color: var(--app-text-sub);
}

.content {
  height: calc(100vh - 60px);
  padding: 16px 24px;
  background: transparent;
}

.breadcrumb {
  margin-bottom: 16px;
}

.page-body {
  min-height: calc(100vh - 140px);
}
</style>
