/**
 * 开发环境登录默认凭据：方便本地联调一键登录，生产构建（DEV=false）为空字符串。
 *
 * <p>仅作用于登录框预填，不绕过后端校验；用显式常量集中定义，便于测试断言与后续改成环境变量覆盖。</p>
 */
export const DEV_LOGIN_USERNAME = import.meta.env.DEV ? 'ADMIN' : ''
export const DEV_LOGIN_PASSWORD = import.meta.env.DEV ? 'admin' : ''
