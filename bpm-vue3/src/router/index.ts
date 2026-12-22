import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { NAV_PATH, ROUTE_NAME, resolveNavigation } from './navigation'

const routes: RouteRecordRaw[] = [
  {
    path: NAV_PATH.LOGIN,
    name: ROUTE_NAME.LOGIN,
    component: () => import('@/views/Login/index.vue'),
    meta: { title: '登录', public: true }
  },
  {
    // 主布局容器：替代 home.html 的顶栏 + 侧栏 + 内容区结构
    path: '/',
    component: () => import('@/layouts/MainLayout.vue'),
    redirect: { path: NAV_PATH.HOME },
    children: [
      {
        path: 'home',
        name: ROUTE_NAME.HOME,
        component: () => import('@/views/Home/index.vue'),
        meta: { title: '驾驶舱' }
      },
      {
        path: 'model-manage',
        name: ROUTE_NAME.MODEL_MANAGE,
        // T-11 流程定义列表页（筛选/分页/JSON，替代 ProcDefManage.html 列表区）
        component: () => import('@/views/ModelManage/index.vue'),
        meta: { title: '流程定义管理' }
      },
      {
        path: 'proc-inst-manage',
        name: ROUTE_NAME.PROC_INST_MANAGE,
        // T-24/T-25 流程实例列表 + 详情/轨迹跳转（替代旧页 procInstManage.html）
        component: () => import('@/views/ProcInstManage/index.vue'),
        meta: { title: '流程实例管理' }
      },
      {
        path: 'system-config',
        // 旧入口兼容：重定向到系统设置第一个二级菜单
        redirect: NAV_PATH.SYSTEM_CONFIG_SYSTEMS
      },
      // 四期 Q-19~Q-25 系统设置（原系统配置页 7 个 Tab 改为二级菜单 + 引擎系统别管理）
      {
        path: 'system-config/system-categories',
        name: ROUTE_NAME.SYSTEM_CONFIG_SYSTEM_CATEGORIES,
        component: () => import('@/views/SystemConfig/index.vue'),
        props: { tab: 'system-categories' },
        meta: { title: '系统别管理' }
      },
      {
        path: 'system-config/systems',
        name: ROUTE_NAME.SYSTEM_CONFIG_SYSTEMS,
        component: () => import('@/views/SystemConfig/index.vue'),
        props: { tab: 'systems' },
        meta: { title: '业务系统与凭证' }
      },
      {
        path: 'system-config/config',
        name: ROUTE_NAME.SYSTEM_CONFIG_CONFIG,
        component: () => import('@/views/SystemConfig/index.vue'),
        props: { tab: 'config' },
        meta: { title: '配置中心' }
      },
      {
        path: 'system-config/notify',
        name: ROUTE_NAME.SYSTEM_CONFIG_NOTIFY,
        component: () => import('@/views/SystemConfig/index.vue'),
        props: { tab: 'notify' },
        meta: { title: '待办通知' }
      },
      {
        path: 'system-config/timeout',
        name: ROUTE_NAME.SYSTEM_CONFIG_TIMEOUT,
        component: () => import('@/views/SystemConfig/index.vue'),
        props: { tab: 'timeout' },
        meta: { title: '超时与工作日历' }
      },
      {
        path: 'system-config/todo',
        name: ROUTE_NAME.SYSTEM_CONFIG_TODO,
        component: () => import('@/views/SystemConfig/index.vue'),
        props: { tab: 'todo' },
        meta: { title: '统一待办' }
      },
      {
        path: 'system-config/identity',
        name: ROUTE_NAME.SYSTEM_CONFIG_IDENTITY,
        component: () => import('@/views/SystemConfig/index.vue'),
        props: { tab: 'identity' },
        meta: { title: '外部人员接口' }
      },
      {
        path: 'system-config/agent',
        name: ROUTE_NAME.SYSTEM_CONFIG_AGENT,
        component: () => import('@/views/SystemConfig/index.vue'),
        props: { tab: 'agent' },
        meta: { title: '代理配置' }
      },
      {
        path: 'task/started',
        name: ROUTE_NAME.TASK_STARTED,
        // U-01 任务管理-我的发起（占位页，流程启动/终止/撤回在 U-11~U-14 接入）
        component: () => import('@/views/TaskManage/Started.vue'),
        meta: { title: '我的发起' }
      },
      {
        path: 'task/todo',
        name: ROUTE_NAME.TASK_TODO,
        // U-01 任务管理-我的待办（占位页，列表/提交/回退/加签在 U-04~U-08 接入）
        component: () => import('@/views/TaskManage/Todo.vue'),
        meta: { title: '我的待办' }
      },
      {
        path: 'task/done',
        name: ROUTE_NAME.TASK_DONE,
        // U-01 任务管理-我的已办（占位页，列表/撤回在 U-09~U-10 接入）
        component: () => import('@/views/TaskManage/Done.vue'),
        meta: { title: '我的已办' }
      },
      {
        path: 'task/read-todo',
        name: ROUTE_NAME.TASK_READ_TODO,
        // U-01 任务管理-我的待阅（占位页，接口/页面在 U-15~U-16 接入）
        component: () => import('@/views/TaskManage/ReadTodo.vue'),
        meta: { title: '我的待阅' }
      },
      {
        path: 'task/read-done',
        name: ROUTE_NAME.TASK_READ_DONE,
        // U-01 任务管理-我的已阅（占位页，接口/页面在 U-15/U-17 接入）
        component: () => import('@/views/TaskManage/ReadDone.vue'),
        meta: { title: '我的已阅' }
      },
      {
        path: 'designer',
        name: ROUTE_NAME.DESIGNER,
        // bpmn-js 流程设计器宿主（编辑 / 查看 / 追踪三态）
        component: () => import('@/views/DesignerV2/index.vue'),
        meta: { title: '流程设计器' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

/**
 * 全局前置守卫（T-08）：受保护页面在刷新后 Pinia 内存态丢失时，
 * 通过探测后端 Session 恢复登录态；无有效 Session 统一跳登录页。
 * 判断逻辑在 navigation.ts 的纯函数中，此处只负责组装上下文与执行重定向。
 */
router.beforeEach(async (to) => {
  const auth = useAuthStore()
  const decision = await resolveNavigation({
    isPublic: to.meta.public === true,
    isAuthenticated: auth.isAuthenticated,
    restoreSession: () => auth.restoreSession()
  })
  if (decision.action === 'redirect') {
    return { path: decision.path }
  }
  return true
})

export default router

