import { describe, expect, it } from 'vitest'
import { DESIGNER_MODE } from './designerUrl'
import { DESIGNER_PATH, buildDesignerPath, parseDesignerQuery } from './designerRoute'

describe('parseDesignerQuery', () => {
  it('缺省时回落 edit 且参数为空串', () => {
    expect(parseDesignerQuery(undefined)).toEqual({
      mode: DESIGNER_MODE.EDIT,
      modelId: '',
      procInstId: ''
    })
  })

  it('解析三种模式并 trim 参数', () => {
    expect(parseDesignerQuery({ mode: 'view', modelId: ' 10005 ' })).toEqual({
      mode: DESIGNER_MODE.VIEW,
      modelId: '10005',
      procInstId: ''
    })
    expect(parseDesignerQuery({ mode: 'trace', modelId: '2503', procInstId: ' 10011 ' })).toEqual({
      mode: DESIGNER_MODE.TRACE,
      modelId: '2503',
      procInstId: '10011'
    })
    expect(parseDesignerQuery({ mode: 'edit' })).toEqual({
      mode: DESIGNER_MODE.EDIT,
      modelId: '',
      procInstId: ''
    })
  })

  it('非法 mode 回落 edit，数组 query 取首项，非字符串归空', () => {
    expect(
      parseDesignerQuery({ mode: 'unknown', modelId: ['123', '456'], procInstId: 99 })
    ).toEqual({
      mode: DESIGNER_MODE.EDIT,
      modelId: '123',
      procInstId: ''
    })
  })
})

describe('buildDesignerPath', () => {
  it('默认带 mode=edit，空参数不写入 query', () => {
    expect(buildDesignerPath({})).toBe(`${DESIGNER_PATH}?mode=edit`)
    expect(buildDesignerPath({ mode: DESIGNER_MODE.EDIT, modelId: '  ', procInstId: '' })).toBe(
      `${DESIGNER_PATH}?mode=edit`
    )
  })

  it('拼接并编码三态参数', () => {
    expect(buildDesignerPath({ mode: DESIGNER_MODE.TRACE, modelId: '2503', procInstId: '10011' })).toBe(
      `${DESIGNER_PATH}?mode=trace&modelId=2503&procInstId=10011`
    )
    expect(buildDesignerPath({ mode: DESIGNER_MODE.VIEW, modelId: 'a b' })).toBe(
      `${DESIGNER_PATH}?mode=view&modelId=a%20b`
    )
  })
})