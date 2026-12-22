import { describe, expect, it } from 'vitest'
import {
  DESIGNER_MESSAGE_SOURCE,
  IFRAME_EVENT,
  isIframeEventName,
  type IframeEventName
} from './compat'
import { RESULT_SUCCESS_CODE, type Result } from '../api/types'

describe('骨架常量契约', () => {
  it('iframe 通信事件名与契约一致', () => {
    const names: IframeEventName[] = [
      IFRAME_EVENT.MODEL_SAVED,
      IFRAME_EVENT.EDITOR_CLOSE,
      IFRAME_EVENT.EDITOR_ERROR,
      IFRAME_EVENT.SESSION_EXPIRED
    ]
    expect(names).toEqual(['model-saved', 'editor-close', 'editor-error', 'session-expired'])
  })

  it('消息来源标识与事件名校验', () => {
    expect(DESIGNER_MESSAGE_SOURCE).toBe('activiti-designer')
    expect(isIframeEventName('model-saved')).toBe(true)
    expect(isIframeEventName('session-expired')).toBe(true)
    expect(isIframeEventName('unknown')).toBe(false)
    expect(isIframeEventName(123)).toBe(false)
  })

  it('统一响应成功码为 0', () => {
    expect(RESULT_SUCCESS_CODE).toBe(0)
  })

  it('Result<T> 结构可正常构造', () => {
    const result: Result<{ id: string }> = { code: 0, data: { id: 'm1' }, message: 'ok' }
    expect(result.code).toBe(RESULT_SUCCESS_CODE)
    expect(result.data.id).toBe('m1')
  })
})
