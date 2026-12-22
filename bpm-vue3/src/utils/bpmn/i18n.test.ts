import { describe, expect, it } from 'vitest'
import { bpmnTranslate } from './i18n'

describe('bpmnTranslate 中文化', () => {
  it('翻译内置上下文菜单与工具文案', () => {
    expect(bpmnTranslate('Delete')).toBe('删除')
    expect(bpmnTranslate('Create user task')).toBe('用户任务')
    expect(bpmnTranslate('Connect to other element')).toBe('连接到其他元素')
    expect(bpmnTranslate('Change element')).toBe('更改元素')
  })

  it('翻译带占位符的追加模板并翻译类型名', () => {
    expect(bpmnTranslate('Append {type}', { type: 'User Task' })).toBe('追加用户任务')
    expect(bpmnTranslate('Append {type}', { type: 'exclusive gateway' })).toBe('追加排他网关')
    expect(bpmnTranslate('Open {element}', { element: 'Task' })).toBe('打开通用任务')
  })

  it('占位符缺失或未命中词条时回落原文', () => {
    expect(bpmnTranslate('Append {type}')).toBe('追加{type}')
    expect(bpmnTranslate('Unknown Label')).toBe('Unknown Label')
    expect(bpmnTranslate('Append {type}', { type: 'Custom Thing' })).toBe('追加Custom Thing')
  })
})