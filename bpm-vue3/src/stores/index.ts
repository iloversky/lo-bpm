// Pinia 在 main.ts 中通过 createPinia() 注入。
// 登录态（auth）在 T-05 实现；系统别字典（dict）在 T-09 实现；
// 首页全局视图偏好（home）在 U-21 实现。
export { useAuthStore } from './auth'
export { useDictStore } from './dict'
export { useHomeStore } from './home'
