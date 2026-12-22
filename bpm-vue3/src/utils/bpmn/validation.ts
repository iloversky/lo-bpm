/**
 * 属性校验工具（D-17 到期日期等）。
 */

/** ISO-8601 时长：P[nD][T[nH][nM][nS]] / PnW / PnY nM 等 */
const ISO_DURATION = /^P(?!$)(\d+Y)?(\d+M)?(\d+W)?(\d+D)?(T(?=\d)(\d+H)?(\d+M)?(\d+(?:\.\d+)?S)?)?$/

/** 日期字面量：yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss */
const DATE_LITERAL = /^\d{4}-\d{2}-\d{2}( \d{2}:\d{2}:\d{2})?$/

/** 表达式：${...} */
const EXPRESSION = /^\$\{[^}]+\}$/

/**
 * 校验 UserTask 到期日期 dueDate。
 *
 * 允许：空值；ISO-8601 时长（如 `P1D`、`PT2H`）；表达式（如 `${dueDate}`）；
 * 日期字面量（yyyy-MM-dd / yyyy-MM-dd HH:mm:ss）。
 * 返回错误文案；合法返回 null。
 */
export function validateDueDate(value: string | null | undefined): string | null {
  const text = (value ?? '').trim()
  if (!text) return null
  if (text.length > 255) return '到期日期长度不能超过 255 字符'
  if (EXPRESSION.test(text)) return null
  if (ISO_DURATION.test(text)) return null
  if (DATE_LITERAL.test(text)) return null
  return '格式不支持：请填写 ISO 时长（如 P1D / PT2H）、表达式（如 ${dueDate}）或 yyyy-MM-dd'
}