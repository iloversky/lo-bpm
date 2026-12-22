/**
 * 触发浏览器下载 Blob（T-19 导出 .bpmn）。
 *
 * <p>通过临时 `<a download>` 触发下载，不改动页面路由；下载触发后立即释放
 * ObjectURL，避免反复导出造成内存泄漏。</p>
 */
export function triggerBlobDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.style.display = 'none'
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
