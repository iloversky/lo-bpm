import { describe, expect, it } from 'vitest'
import { parseExportFilename } from './filename'

describe('parseExportFilename', () => {
  /** 后端按 GBK→ISO-8859-1 写入响应头后，浏览器读到的“测试流程”形态字符串 */
  const gbkMojibake = String.fromCharCode(0xb2, 0xe2, 0xca, 0xd4, 0xc1, 0xf7, 0xb3, 0xcc)

  it('解析普通带引号的 filename', () => {
    expect(parseExportFilename('attachment;filename="demo.bpmn"')).toBe('demo.bpmn')
    expect(parseExportFilename('attachment; filename=demo.bpmn')).toBe('demo.bpmn')
  })

  it('把 GBK→latin1 的中文文件名解码回中文', () => {
    expect(parseExportFilename(`attachment;filename=${gbkMojibake}.bpmn`)).toBe('测试流程.bpmn')
  })

  it('优先解析 RFC 5987 的 filename*（UTF-8 百分号编码）', () => {
    expect(parseExportFilename("attachment; filename*=UTF-8''%E6%B5%8B%E8%AF%95.bpmn")).toBe(
      '测试.bpmn'
    )
  })

  it('去掉路径部分，避免响应头携带目录', () => {
    expect(parseExportFilename('attachment;filename="..\\\\evil\\\\a.bpmn"')).toBe('a.bpmn')
  })

  it('缺失、空值或仅路径时返回 null', () => {
    expect(parseExportFilename(null)).toBeNull()
    expect(parseExportFilename('attachment')).toBeNull()
    expect(parseExportFilename('attachment;filename=')).toBeNull()
    expect(parseExportFilename('attachment;filename="////"')).toBeNull()
  })
})