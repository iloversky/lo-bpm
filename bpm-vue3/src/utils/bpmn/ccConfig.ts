import { ModdleElement, ModdleLike, getExtensionElements, replaceExtensionElements } from './extension'

/** 知会（待阅配置）扩展元素本地类型名，对应 XML `<flowable:ccConfig>` */
export const CC_CONFIG_ELEMENT = 'CcConfig'

/** 知会对象类型（与后端 CcConfig.TYPE_* / 二期契约一致） */
export const CC_TYPE = {
  USER: 'USER',
  ROLE: 'ROLE',
  STARTER: 'STARTER',
  SUBMITTER: 'SUBMITTER',
  VAR: 'VAR'
} as const

/** 知会对象类型联合 */
export type CcType = (typeof CC_TYPE)[keyof typeof CC_TYPE]

/** 前端可选的知会对象类型列表 */
export const CC_TYPE_OPTIONS: ReadonlyArray<{ value: CcType; label: string }> = [
  { value: CC_TYPE.USER, label: '指定用户' },
  { value: CC_TYPE.ROLE, label: '指定角色' },
  { value: CC_TYPE.STARTER, label: '流程发起人' },
  { value: CC_TYPE.SUBMITTER, label: '提交人' },
  { value: CC_TYPE.VAR, label: '流程变量' }
]

/** 单条知会配置 */
export interface CcConfigItem {
  ccType: string
  ccValue: string
}

/** 从 UserTask 等节点读取 ccConfig（无配置返回空数组） */
export function readCcConfig(bo: ModdleElement | null | undefined): CcConfigItem[] {
  return getExtensionElements(bo, CC_CONFIG_ELEMENT).map((el) => ({
    ccType: el.ccType === null || el.ccType === undefined ? '' : String(el.ccType),
    ccValue: el.ccValue === null || el.ccValue === undefined ? '' : String(el.ccValue)
  }))
}

/** 将 ccConfig 写回节点 extensionElements（覆盖同类型元素、保留其它扩展元素） */
export function writeCcConfig(
  bo: ModdleElement | null | undefined,
  moddle: ModdleLike,
  items: ReadonlyArray<CcConfigItem>
): ModdleElement[] {
  const propsList = items.map((item) => ({
    ccType: item.ccType,
    ccValue: item.ccValue
  }))
  return replaceExtensionElements(bo, CC_CONFIG_ELEMENT, propsList, moddle)
}