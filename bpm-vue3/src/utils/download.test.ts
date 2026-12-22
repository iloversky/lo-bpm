import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { triggerBlobDownload } from './download'

describe('triggerBlobDownload', () => {
  const originalCreate = URL.createObjectURL
  const originalRevoke = URL.revokeObjectURL

  beforeEach(() => {
    URL.createObjectURL = vi.fn(() => 'blob:mock-url')
    URL.revokeObjectURL = vi.fn()
  })

  afterEach(() => {
    URL.createObjectURL = originalCreate
    URL.revokeObjectURL = originalRevoke
    vi.restoreAllMocks()
  })

  it('创建临时链接触发下载，并在下载后释放对象 URL', () => {
    let clickedHref: string | null = null
    let clickedDownload: string | null = null
    let clickedWhileAttached = false
    const clickSpy = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(function (this: HTMLAnchorElement) {
        clickedHref = this.getAttribute('href')
        clickedDownload = this.getAttribute('download')
        clickedWhileAttached = document.body.contains(this)
      })
    const blob = new Blob(['<definitions/>'], { type: 'application/octet-stream' })

    triggerBlobDownload(blob, '报销流程.bpmn')

    expect(URL.createObjectURL).toHaveBeenCalledWith(blob)
    expect(clickSpy).toHaveBeenCalledTimes(1)
    expect(clickedWhileAttached).toBe(true)
    expect(clickedHref).toBe('blob:mock-url')
    expect(clickedDownload).toBe('报销流程.bpmn')
    // 触发后临时链接已从 body 移除，对象 URL 已释放
    expect(document.querySelectorAll('a[download]')).toHaveLength(0)
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:mock-url')
  })
})
