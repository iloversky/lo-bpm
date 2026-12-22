import type { ModdleElement, ModdleLike } from '@/utils/bpmn/extension'

/** 属性面板通用读取：任意值转字符串 */
export function str(value: unknown): string {
  if (value === null || value === undefined) return ''
  return typeof value === 'string' ? value : String(value)
}

/** 属性面板通用读取：任意值转布尔（兼容 'true' 字符串） */
export function bool(value: unknown): boolean {
  return value === true || value === 'true'
}

/** 读取 documentation 文本 */
export function readDocumentation(bo: ModdleElement): string {
  const docs = bo.documentation as ModdleElement[] | undefined
  if (!Array.isArray(docs) || docs.length === 0) return ''
  const first = docs[0]
  return first && first.text !== undefined && first.text !== null ? String(first.text) : ''
}

/** 写入 documentation（空文本移除） */
export function writeDocumentation(bo: ModdleElement, moddle: ModdleLike | null | undefined, text: string): void {
  const value = text.trim()
  if (!value) {
    delete bo.documentation
    return
  }
  if (moddle) {
    bo.documentation = [moddle.create('bpmn:Documentation', { text: value })]
  } else {
    bo.documentation = [{ $type: 'bpmn:Documentation', text: value }]
  }
}

/** 创建 moddle 元素的安全包装（moddle 为空时返回普通对象，仅测试环境兜底） */
export function createElement(
  moddle: ModdleLike | null | undefined,
  type: string,
  attrs: Record<string, unknown>
): ModdleElement {
  if (moddle) {
    return moddle.create(type, attrs)
  }
  return { $type: type, ...attrs }
}

/** 沿 $parent 查找 bpmn:Definitions 根对象（找不到返回 null） */
export function findDefinitions(bo: ModdleElement | null | undefined): ModdleElement | null {
  let current = bo as (ModdleElement & { $parent?: ModdleElement }) | null | undefined
  for (let depth = 0; depth < 10 && current; depth++) {
    if (current.$type === 'bpmn:Definitions') return current
    current = current.$parent
  }
  return null
}

/** Definitions 根定义 key → BPMN 类型名映射 */
const ROOT_DEFINITION_TYPES: Record<'messages' | 'signals' | 'dataStores' | 'errors', string> = {
  messages: 'bpmn:Message',
  signals: 'bpmn:Signal',
  dataStores: 'bpmn:DataStore',
  errors: 'bpmn:Error'
}

/** 读取 Definitions.rootElements 下的指定根定义列表（messages / signals / dataStores / errors） */
export function getDefinitionList(
  bo: ModdleElement | null | undefined,
  key: 'messages' | 'signals' | 'dataStores' | 'errors'
): ModdleElement[] {
  const defs = findDefinitions(bo)
  if (!defs) return []
  const roots = Array.isArray(defs.rootElements) ? (defs.rootElements as ModdleElement[]) : []
  const targetType = ROOT_DEFINITION_TYPES[key]
  return roots.filter((el) => el && el.$type === targetType)
}

/**
 * 重写 Definitions.rootElements 下的指定根定义列表，保留其它根元素（Process / Collaboration 等）。
 *
 * <p>bpmn-moddle 的 Definitions 仅序列化 rootElements，直接挂 `definitions.messages`
 * 等自定义字段不会进入 XML，因此统一通过 rootElements 读写。</p>
 */
export function setDefinitionList(
  bo: ModdleElement | null | undefined,
  key: 'messages' | 'signals' | 'dataStores' | 'errors',
  list: ModdleElement[]
): void {
  const defs = findDefinitions(bo)
  if (!defs) return
  const roots = Array.isArray(defs.rootElements) ? ([...defs.rootElements] as ModdleElement[]) : []
  const targetType = ROOT_DEFINITION_TYPES[key]
  const filtered = roots.filter((el) => !el || el.$type !== targetType)
  defs.rootElements = [...filtered, ...list]
}

/** 生成当前定义列表内不重复的本地 id（如 Message_1 / Signal_1） */
export function nextLocalId(prefix: string, existing: ModdleElement[]): string {
  const used = new Set(existing.map((item) => str(item.id)))
  let index = existing.length + 1
  while (used.has(`${prefix}_${index}`)) index += 1
  return `${prefix}_${index}`
}