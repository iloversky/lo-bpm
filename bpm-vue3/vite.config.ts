import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vitest/config'
import { loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

// 需要代理到后端的路径前缀（登录/登出与业务接口）
const PROXY_PATHS = [
  '/login',
  '/logOut',
  '/api',
  '/procOperate',
  '/restOperate'
]

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  const proxyTarget = env.VITE_PROXY_TARGET || 'http://127.0.0.1:8889'
  const useProxy = env.VITE_USE_PROXY === 'true'

  // 后端绝对重定向（如 Location: http://127.0.0.1:8889/home;jsessionid=xxx）改写成同源相对路径，
  // 避免浏览器 fetch 跟随 302 时跳出 dev server 去访问后端端口（丢 Cookie / 暴露后端地址）。
  // 生产环境由 Nginx proxy_redirect 做等价处理。
  const targetOrigin = new URL(proxyTarget).origin
  const rewriteRedirect = (proxy: {
    on: (event: string, cb: (res: { headers: Record<string, string | string[] | undefined> }) => void) => void
  }) => {
    proxy.on('proxyRes', (res) => {
      for (const header of ['location', 'refresh']) {
        const value = res.headers[header]
        if (typeof value === 'string' && value.includes(targetOrigin)) {
          res.headers[header] = value.split(targetOrigin).join('')
        }
      }
    })
  }

  // 生产同域部署不生成任何代理配置；proxy 仅开发/测试期生效
  const proxy = useProxy
    ? Object.fromEntries(
        PROXY_PATHS.map((path) => [
          path,
          {
            target: proxyTarget,
            changeOrigin: true,
            configure: rewriteRedirect,
            ...(path === '/login'
              ? {
                  // GET /login 交给 Vue 路由渲染登录页；仅 POST /login 转发到后端复用现有登录接口。
                  // 生产 Nginx 需做同样区分，见 docs/生产部署配置说明.md。
                  // Vite bypass 语义：返回字符串→next() 走 SPA；返回 undefined→继续代理到后端。
                  bypass: (req: { method?: string }) => (req.method === 'GET' ? '/login' : undefined)
                }
              : {})
          }
        ])
      )
    : undefined

  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url))
      }
    },
    server: {
      port: 5173,
      proxy
    },
    test: {
      environment: 'jsdom',
      include: ['src/**/*.test.ts'],
      globals: true,
      // Windows 下并行 worker 写临时目录偶发 EPERM，关闭文件级并行保证稳定
      fileParallelism: false
    }
  }
})
