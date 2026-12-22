import { BPMN_TYPE, engineAttrName, engineTypeName } from './engine'

/** moddle 元素最小形状（避免在工具层强依赖 bpmn-js 内部类型） */
export interface ModdleElement {
  $type: string
  $attrs?: Record<string, unknown>
  [key: string]: unknown
}

/** 带 extensionElements 的 BPMN 业务对象（节点/流程等） */
export interface ExtensionHost extends ModdleElement {
  extensionElements?: ModdleElement & { values?: ModdleElement[] }
}

/** moddle 实例最小形状（bpmn-js 注入的 moddle 满足） */
export interface ModdleLike {
  create(type: string, attrs?: Record<string, unknown>): ModdleElement
}

/**
 * 读取引擎扩展属性（如 flowable:assignee / flowable:formKey）。
 *
 * <p>未在 moddle 描述中声明的扩展属性会被 bpmn-moddle 收进 `$attrs`，
 * 键名为带前缀的完整名（如 `flowable:assignee`）。</p>
 */
export function getEngineAttr(bo: ExtensionHost | null | undefined, name: string): string {
  if (!bo) return ''
  const key = engineAttrName(name)
  const fromAttrs = bo.$attrs ? bo.$attrs[key] : undefined
  const value = fromAttrs !== undefined ? fromAttrs : bo[name]
  if (value === null || value === undefined) return ''
  return typeof value === 'string' ? value : String(value)
}

/**
 * 写入/删除引擎扩展属性。空值表示删除该属性（导出 XML 中不出现）。
 */
export function setEngineAttr(bo: ExtensionHost | null | undefined, name: string, value: string | null | undefined): void {
  if (!bo) return
  const key = engineAttrName(name)
  if (value === null || value === undefined || value === '') {
    if (bo.$attrs) {
      delete bo.$attrs[key]
    }
    return
  }
  if (!bo.$attrs) {
    bo.$attrs = {}
  }
  bo.$attrs[key] = value
}

/** 读取节点 extensionElements 列表（无则空数组） */
export function getExtensionValues(bo: ExtensionHost | null | undefined): ModdleElement[] {
  if (!bo || !bo.extensionElements || !Array.isArray(bo.extensionElements.values)) {
    return []
  }
  return bo.extensionElements.values
}

/** 读取指定引擎类型的扩展元素（localTypeName 不带前缀，如 CcConfig） */
export function getExtensionElements(
  bo: ExtensionHost | null | undefined,
  localTypeName: string
): ModdleElement[] {
  const targetType = engineTypeName(localTypeName)
  return getExtensionValues(bo).filter((el) => el && el.$type === targetType)
}

/**
 * 用给定的属性列表重写某类扩展元素（保留其他类型的扩展元素）。
 *
 * @param bo            目标 BPMN 业务对象
 * @param localTypeName 引擎类型本地名（如 CcConfig）
 * @param propsList     每个元素要写入的属性
 * @param moddle        bpmn-js 注入的 moddle（用于 create）
 * @returns 新建的扩展元素列表
 */
export function replaceExtensionElements(
  bo: ExtensionHost | null | undefined,
  localTypeName: string,
  propsList: Array<Record<string, unknown>>,
  moddle: ModdleLike
): ModdleElement[] {
  if (!bo) return []
  const targetType = engineTypeName(localTypeName)
  const existingValues = getExtensionValues(bo)
  const kept = existingValues.filter((el) => el && el.$type !== targetType)
  const created: ModdleElement[] = []
  for (const props of propsList) {
    const element = moddle.create(targetType, props)
    // 防御性清理：个别调用链下响应式代理可能把 $type 写进 $attrs，导出会成为非法 XML 属性
    if (element.$attrs && typeof element.$attrs === 'object') {
      const attrs = element.$attrs as Record<string, unknown>
      for (const key of Object.keys(attrs)) {
        if (key.startsWith('$')) delete attrs[key]
      }
    }
    created.push(element)
    kept.push(element)
  }
  if (kept.length === 0) {
    delete bo.extensionElements
    return created
  }
  if (!bo.extensionElements) {
    bo.extensionElements = moddle.create(BPMN_TYPE.EXTENSION_ELEMENTS, { values: [] }) as ExtensionHost['extensionElements']
  }
  if (!bo.extensionElements) {
    return created
  }
  if (!Array.isArray(bo.extensionElements.values)) {
    bo.extensionElements.values = []
  }
  bo.extensionElements.values = kept
  return created
}