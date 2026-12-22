import type { GlobalThemeOverrides } from 'naive-ui'

/**
 * 深色玻璃拟态主题（U-20，C-27）。
 *
 * <p>视觉规格提取自参考设计稿 `https://mcn3j5qbftsp.doubao.link/app/app_17m7fgez9f3`：
 * 底色 #070b18 / #0d1326，卡片 rgba(255,255,255,.045) + 1px rgba(255,255,255,.09) 边框，
 * 圆角 18px，强调色 indigo #6366f1 → violet #8b5cf6 → cyan #22d3ee。</p>
 *
 * <p>本文件同时导出 CSS 变量，供页面级 scoped 样式引用。所有硬编码色必须走
 * {@link DARK_TOKENS} 或 themeOverrides，不得再在 .vue 里直接写 #888 / #999 等，
 * 否则暗色下对比度不达标（C-27）。</p>
 */

/** 主题色板：与参考稿一致 */
export const DARK_TOKENS = {
  /** 页面底色 */
  bg: '#070b18',
  /** 次级底色（卡片内部、图表分割区） */
  bg2: '#0d1326',
  /** 卡片玻璃底 */
  card: 'rgba(255, 255, 255, 0.045)',
  /** 卡片悬浮底 */
  cardHover: 'rgba(255, 255, 255, 0.07)',
  /** 列表项底 */
  item: 'rgba(255, 255, 255, 0.03)',
  /** 玻璃边框 */
  border: 'rgba(255, 255, 255, 0.09)',
  /** 边框悬浮态（靛蓝） */
  borderHover: 'rgba(99, 102, 241, 0.4)',
  /** 主文字 */
  text: '#e8ecf7',
  /** 次文字 */
  textSub: '#93a0bd',
  /** 弱文字 */
  textMute: '#64728f',
  /** 靛蓝 */
  indigo: '#6366f1',
  /** 紫罗兰 */
  violet: '#8b5cf6',
  /** 青色 */
  cyan: '#22d3ee',
  /** 成功绿 */
  green: '#10b981',
  /** 警告琥珀 */
  amber: '#f59e0b',
  /** 危险红 */
  red: '#ef4444',
  /** 信息蓝 */
  blue: '#3b82f6',
  /** 卡片圆角 */
  radius: '18px',
  /** 列表项圆角 */
  radiusSm: '14px'
} as const

/**
 * 暗色下的 CSS 变量。
 *
 * <p>注入到根元素，页面 scoped 样式统一用 var(--app-xxx) 取值，
 * 保证全站换色只需改这一处。</p>
 */
export const DARK_CSS_VARS: Record<string, string> = {
  '--app-bg': DARK_TOKENS.bg,
  '--app-bg-2': DARK_TOKENS.bg2,
  '--app-card': DARK_TOKENS.card,
  '--app-card-hover': DARK_TOKENS.cardHover,
  '--app-item': DARK_TOKENS.item,
  '--app-border': DARK_TOKENS.border,
  '--app-border-hover': DARK_TOKENS.borderHover,
  '--app-text': DARK_TOKENS.text,
  '--app-text-sub': DARK_TOKENS.textSub,
  '--app-text-mute': DARK_TOKENS.textMute,
  '--app-indigo': DARK_TOKENS.indigo,
  '--app-violet': DARK_TOKENS.violet,
  '--app-cyan': DARK_TOKENS.cyan,
  '--app-green': DARK_TOKENS.green,
  '--app-amber': DARK_TOKENS.amber,
  '--app-red': DARK_TOKENS.red,
  '--app-blue': DARK_TOKENS.blue,
  '--app-radius': DARK_TOKENS.radius,
  '--app-radius-sm': DARK_TOKENS.radiusSm
}

/**
 * Naive UI 暗色主题覆盖。
 *
 * <p>统一卡片/表格/弹窗/抽屉的玻璃质感：半透明白底 + 浅描边 + 大圆角，
 * 消除默认暗色主题的纯灰块感。</p>
 */
export const darkThemeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: DARK_TOKENS.indigo,
    primaryColorHover: '#818cf8',
    primaryColorPressed: '#4f46e5',
    primaryColorSuppl: '#818cf8',
    infoColor: DARK_TOKENS.blue,
    successColor: DARK_TOKENS.green,
    warningColor: DARK_TOKENS.amber,
    errorColor: DARK_TOKENS.red,
    textColorBase: DARK_TOKENS.text,
    textColor1: DARK_TOKENS.text,
    textColor2: DARK_TOKENS.textSub,
    textColor3: DARK_TOKENS.textMute,
    borderColor: DARK_TOKENS.border,
    dividerColor: DARK_TOKENS.border,
    hoverColor: 'rgba(255, 255, 255, 0.06)',
    bodyColor: DARK_TOKENS.bg,
    cardColor: 'rgba(255, 255, 255, 0.045)',
    modalColor: DARK_TOKENS.bg2,
    popoverColor: DARK_TOKENS.bg2,
    tableHeaderColor: 'rgba(255, 255, 255, 0.04)',
    tableColor: 'transparent',
    tableColorHover: 'rgba(255, 255, 255, 0.05)',
    tableColorStriped: 'transparent',
    borderRadius: '10px',
    borderRadiusSmall: '8px',
    fontFamily:
      '"Noto Sans SC", -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif'
  },
  Card: {
    color: 'rgba(255, 255, 255, 0.045)',
    borderColor: DARK_TOKENS.border,
    borderRadius: DARK_TOKENS.radius,
    paddingMedium: '20px'
  },
  DataTable: {
    thTextColor: DARK_TOKENS.textSub,
    tdTextColor: DARK_TOKENS.text,
    borderColor: DARK_TOKENS.border,
    thPaddingMedium: '10px 12px',
    tdPaddingMedium: '10px 12px'
  },  InternalSelection: {
    color: 'rgba(255, 255, 255, 0.05)',
    borderRadius: '10px'
  },
  Modal: {
    color: DARK_TOKENS.bg2,
    borderRadius: '16px'
  },
  Drawer: {
    color: DARK_TOKENS.bg2
  },
  Popover: {
    color: DARK_TOKENS.bg2
  },
  Tag: {
    borderRadius: '10px'
  },
  Button: {
    borderRadiusMedium: '10px',
    borderRadiusSmall: '8px'
  },
  Input: {
    borderRadius: '10px',
    color: 'rgba(255, 255, 255, 0.05)'
  },
  Select: {
    peers: {
      InternalSelection: {
        borderRadius: '10px',
        color: 'rgba(255, 255, 255, 0.05)'
      }
    }
  }
}
