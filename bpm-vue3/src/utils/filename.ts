/**
 * 下载文件名解析工具。
 *
 * <p>历史背景：经典设计器的导出接口用 `new String(fileName.getBytes("gbk"), "iso8859-1")`
 * 写 Content-Disposition，浏览器读到的字符串是"每个 GBK 字节映射成 latin1 字符"，
 * 因此保留 GBK 还原分支；新版 `/api/designer/models/{id}/export` 已按 RFC 5987 写
 * `filename*=UTF-8''...`，优先命中该分支。</p>
 */

/** 去掉路径部分与首尾空白，避免响应头中的文件名携带目录 */
function sanitizeFileName(name: string): string | null {
  const trimmed = name.trim()
  if (!trimmed) return null
  const base = trimmed.split(/[\\/]/).pop()?.trim() ?? ''
  return base || null
}

/**
 * 解码 GBK 响应头文本。
 *
 * <p>把字符码还原为字节后按 GBK 解码；已是正常文本（含 >0xff 字符）时原样返回。</p>
 */
function decodeGbkHeaderText(raw: string): string {
  const codes: number[] = []
  for (let i = 0; i < raw.length; i++) {
    const code = raw.charCodeAt(i)
    if (code > 0xff) return raw
    codes.push(code)
  }
  if (typeof TextDecoder === 'undefined') return raw
  try {
    return new TextDecoder('gbk').decode(new Uint8Array(codes))
  } catch {
    return raw
  }
}

/**
 * 从 Content-Disposition 响应头解析下载文件名。
 *
 * <p>优先支持 RFC 5987 的 `filename*=UTF-8''...`；否则读取 `filename=`
 * 并按 GBK→ISO-8859-1 的历史写法解码。解析不出或为空时返回 null，由调用方回退。</p>
 *
 * @param contentDisposition Content-Disposition 响应头值
 * @returns 文件名；无法解析返回 null
 */
export function parseExportFilename(contentDisposition: string | null): string | null {
  if (!contentDisposition) return null

  const starMatch = contentDisposition.match(/filename\*\s*=\s*([^;]+)/i)
  if (starMatch) {
    let value = starMatch[1].trim().replace(/^["']|["']$/g, '')
    const charsetIndex = value.indexOf("''")
    if (charsetIndex >= 0) value = value.slice(charsetIndex + 2)
    try {
      const name = sanitizeFileName(decodeURIComponent(value))
      if (name) return name
    } catch {
      // 非法百分号编码时回退到 filename 分支
    }
  }

  const plainMatch = contentDisposition.match(/filename\s*=\s*(?:"([^"]*)"|([^;]+))/i)
  if (!plainMatch) return null
  const raw = (plainMatch[1] ?? plainMatch[2] ?? '').trim()
  if (!raw) return null
  return sanitizeFileName(decodeGbkHeaderText(raw))
}