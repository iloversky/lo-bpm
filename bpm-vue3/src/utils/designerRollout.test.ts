import { describe, expect, it } from 'vitest'
import {
  DESIGNER_CATEGORY_NEW,
  resolveModelDesignerRoute,
  resolveTraceDesignerRoute
} from './designerRollout'

describe('designerRollout（Q-09 经典设计器下线后）', () => {
  it('编辑与查看统一进入新版设计器', () => {
    expect(resolveModelDesignerRoute('edit', 41, null)).toEqual({
      name: 'designer',
      query: { mode: 'edit', modelId: '41' }
    })
    expect(resolveModelDesignerRoute('view', 42, DESIGNER_CATEGORY_NEW)).toEqual({
      name: 'designer',
      query: { mode: 'view', modelId: '42' }
    })
  })

  it('追踪态统一进入新版设计器', () => {
    expect(resolveTraceDesignerRoute('PI-1', '41', null)).toEqual({
      name: 'designer',
      query: { mode: 'trace', modelId: '41', procInstId: 'PI-1' }
    })
  })
})
