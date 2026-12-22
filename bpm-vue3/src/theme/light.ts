import type { GlobalThemeOverrides } from 'naive-ui'

/**
 * 设计器亮色主题（主题 2，参考 Camunda Web Modeler / bpmn.io 的浅色工作区风格）。
 *
 * <p>仅作用于设计器页（通过嵌套 NConfigProvider 局部生效），不改动全站深色主题。
 * 画布：浅灰白底 + 点阵网格；图元：白底 + 深灰蓝描边；交互强调色：蓝色 #2563eb。</p>
 */
export const LIGHT_TOKENS = {
  bg: '#f8fafc',
  bg2: '#ffffff',
  card: '#ffffff',
  cardHover: '#f1f5f9',
  item: '#f8fafc',
  border: '#e2e8f0',
  borderHover: '#93c5fd',
  text: '#0f172a',
  textSub: '#475569',
  textMute: '#64748b',
  primary: '#2563eb',
  primaryHover: '#3b82f6',
  primaryPressed: '#1d4ed8',
  primarySoft: '#eff6ff',
  violet: '#7c3aed',
  green: '#059669',
  amber: '#d97706',
  red: '#dc2626',
  radius: '16px',
  radiusSm: '10px'
} as const

/**
 * 设计器亮色主题的 Naive UI 覆盖。
 * 保证工具箱/属性面板中的输入框、下拉框、按钮、弹窗与亮色工作区一致。
 */
export const lightThemeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: LIGHT_TOKENS.primary,
    primaryColorHover: LIGHT_TOKENS.primaryHover,
    primaryColorPressed: LIGHT_TOKENS.primaryPressed,
    primaryColorSuppl: LIGHT_TOKENS.primaryHover,
    infoColor: LIGHT_TOKENS.primary,
    successColor: LIGHT_TOKENS.green,
    warningColor: LIGHT_TOKENS.amber,
    errorColor: LIGHT_TOKENS.red,
    textColorBase: LIGHT_TOKENS.text,
    textColor1: LIGHT_TOKENS.text,
    textColor2: LIGHT_TOKENS.textSub,
    textColor3: LIGHT_TOKENS.textMute,
    borderColor: LIGHT_TOKENS.border,
    dividerColor: LIGHT_TOKENS.border,
    hoverColor: 'rgba(15, 23, 42, 0.04)',
    bodyColor: LIGHT_TOKENS.bg,
    cardColor: '#ffffff',
    modalColor: '#ffffff',
    popoverColor: '#ffffff',
    tableHeaderColor: '#f8fafc',
    tableColor: '#ffffff',
    tableColorHover: '#f8fafc',
    borderRadius: '10px',
    borderRadiusSmall: '8px',
    fontFamily:
      '"Noto Sans SC", -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei", sans-serif'
  },
  Card: {
    color: '#ffffff',
    borderColor: LIGHT_TOKENS.border,
    borderRadius: '16px',
    paddingMedium: '20px'
  },
  Button: {
    borderRadiusMedium: '10px',
    borderRadiusSmall: '8px'
  },
  Input: {
    color: '#ffffff',
    colorFocus: '#ffffff',
    textColor: LIGHT_TOKENS.text,
    placeholderColor: '#94a3b8',
    caretColor: LIGHT_TOKENS.primary,
    border: '1px solid #cbd5e1',
    borderHover: '1px solid #93c5fd',
    borderFocus: `1px solid ${LIGHT_TOKENS.primary}`,
    boxShadowFocus: '0 0 0 2px rgba(37, 99, 235, 0.14)',
    borderRadius: '8px'
  },
  InternalSelection: {
    color: '#ffffff',
    colorActive: '#ffffff',
    textColor: LIGHT_TOKENS.text,
    placeholderColor: '#94a3b8',
    arrowColor: '#64748b',
    border: '1px solid #cbd5e1',
    borderHover: '1px solid #93c5fd',
    borderFocus: `1px solid ${LIGHT_TOKENS.primary}`,
    borderActive: `1px solid ${LIGHT_TOKENS.primary}`,
    boxShadowFocus: '0 0 0 2px rgba(37, 99, 235, 0.14)',
    boxShadowActive: '0 0 0 2px rgba(37, 99, 235, 0.14)',
    borderRadius: '8px'
  },
  Select: {
    peers: {
      InternalSelection: {
        color: '#ffffff',
        colorActive: '#ffffff',
        textColor: LIGHT_TOKENS.text,
        placeholderColor: '#94a3b8',
        border: '1px solid #cbd5e1',
        borderHover: '1px solid #93c5fd',
        borderFocus: `1px solid ${LIGHT_TOKENS.primary}`,
        borderActive: `1px solid ${LIGHT_TOKENS.primary}`,
        boxShadowFocus: '0 0 0 2px rgba(37, 99, 235, 0.14)',
        boxShadowActive: '0 0 0 2px rgba(37, 99, 235, 0.14)',
        borderRadius: '8px'
      }
    }
  },
  Modal: {
    color: '#ffffff',
    borderRadius: '16px'
  },
  Tag: {
    borderRadius: '8px'
  }
}