/**
 * BPMN XML 规范化/对照工具（三期 P4 D-23）。
 *
 * <p>用于「同一张图由经典版/新版设计器分别产出」的结构化 diff：
 * 忽略 BPMNDI 图形坐标（bpmndi/omgdc/omgdi 命名空间元素）、命名空间前缀、属性顺序、
 * 子元素顺序与缩进空白；保留元素结构、属性名（localName）与值、文本内容（如条件表达式）。
 * 规范化后字符串完全一致即判定结构等价。</p>
 */

const DI_NS_MARKERS = ['BPMN/20100524/DI', 'DD/20100524/DC', 'DD/20100524/DI']
const XSI_NS = 'http://www.w3.org/2001/XMLSchema-instance'

function isDiNamespace(ns: string | null | undefined): boolean {
  if (!ns) return false
  return DI_NS_MARKERS.some((marker) => ns.includes(marker))
}

function escapeText(value: string): string {
  return value.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
}

function escapeAttr(value: string): string {
  return escapeText(value).replace(/"/g, '&quot;')
}

function serializeElement(el: Element): string {
  const tag = el.localName
  const attrs: Array<{ name: string; value: string }> = []
  for (const attr of Array.from(el.attributes)) {
    const ns = attr.namespaceURI || ''
    // 忽略命名空间声明与 xsi:type（旧设计器常带 tFormalExpression，新版可省略）
    if (ns === 'http://www.w3.org/2000/xmlns/' || attr.name === 'xmlns' || attr.name.startsWith('xmlns:')) continue
    if (ns === XSI_NS && attr.localName === 'type') continue
    attrs.push({ name: attr.localName, value: attr.value })
  }
  attrs.sort((a, b) => a.name.localeCompare(b.name))
  const attrText = attrs.length ? ' ' + attrs.map((a) => `${a.name}="${escapeAttr(a.value)}"`).join(' ') : ''

  const childElements: string[] = []
  let directText = ''
  for (const node of Array.from(el.childNodes)) {
    if (node.nodeType === 3) {
      directText += node.nodeValue || ''
    } else if (node.nodeType === 1) {
      const child = node as Element
      if (isDiNamespace(child.namespaceURI)) continue
      childElements.push(serializeElement(child))
    }
  }
  const text = directText.trim()
  childElements.sort()
  if (!text && childElements.length === 0) return `<${tag}${attrText} />`
  const body = (text ? escapeText(text) : '') + childElements.join('')
  return `<${tag}${attrText}>${body}</${tag}>`
}

/**
 * 规范化 BPMN XML（去除 DI/前缀/顺序差异）为可比较字符串。
 *
 * @throws Error 当 XML 解析失败时抛出中文错误
 */
export function canonicalizeBpmn(xml: string): string {
  const source = (xml || '').trim()
  if (!source) throw new Error('BPMN XML 为空，无法规范化')
  let doc: Document
  if (typeof DOMParser !== 'undefined') {
    doc = new DOMParser().parseFromString(source, 'application/xml')
  } else {
    throw new Error('当前环境不支持 XML 解析（缺少 DOMParser）')
  }
  const parserError = doc.getElementsByTagName('parsererror')
  if (parserError.length > 0 || !doc.documentElement) {
    throw new Error('BPMN XML 解析失败，无法规范化')
  }
  return serializeElement(doc.documentElement)
}

export interface BpmnCompareResult {
  equal: boolean
  canonicalOld: string
  canonicalNew: string
  /** 首个差异位置附近片段（相等时为空串） */
  diffSnippet: string
}

/**
 * 对照两份 BPMN XML（忽略 DI 坐标/命名空间前缀/属性与子元素顺序）。
 */
export function compareBpmnCanonical(oldXml: string, newXml: string): BpmnCompareResult {
  const canonicalOld = canonicalizeBpmn(oldXml)
  const canonicalNew = canonicalizeBpmn(newXml)
  if (canonicalOld === canonicalNew) {
    return { equal: true, canonicalOld, canonicalNew, diffSnippet: '' }
  }
  let index = 0
  const max = Math.min(canonicalOld.length, canonicalNew.length)
  while (index < max && canonicalOld[index] === canonicalNew[index]) index++
  const start = Math.max(0, index - 80)
  const end = index + 160
  return {
    equal: false,
    canonicalOld,
    canonicalNew,
    diffSnippet: `差异位置 ${index}：old「${canonicalOld.slice(start, end)}」 vs new「${canonicalNew.slice(start, end)}」`
  }
}