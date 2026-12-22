import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import { useAuthStore } from './stores'
import { LOGIN_PATH, setSessionTimeoutHandler } from './utils/request'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)

// 请求层识别到会话过期（logStat=timeout / 302→/login）时：
// 清除本地登录态并跳转登录页。回调在此注入，避免 request 层与 store/router 循环依赖。
setSessionTimeoutHandler(() => {
  useAuthStore(pinia).reset()
  if (router.currentRoute.value.path !== LOGIN_PATH) {
    void router.push({ path: LOGIN_PATH })
  }
})

app.mount('#app')
