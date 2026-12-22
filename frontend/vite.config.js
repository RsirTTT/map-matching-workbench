import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { defaultView } from './src/map/defaultView.js'

export default defineConfig(({ command, mode, isPreview }) => {
  const env = loadEnv(mode, process.cwd(), ['VITE_', 'DEV_'])
  // 构建时也校验视角配置，避免打包成功后浏览器才报错。
  defaultView(env)
  const config = { plugins: [vue()] }
  // 打包后的页面由 Spring Boot 同源提供，仅本地开发需要代理。
  if (command === 'serve' && !isPreview) {
    const port = Number(env.DEV_SERVER_PORT)
    if (!Number.isInteger(port) || port < 1 || port > 65535) {
      throw new Error('DEV_SERVER_PORT 应为 1 到 65535 之间的整数')
    }
    const target = URL.canParse(env.DEV_API_TARGET) && new URL(env.DEV_API_TARGET)
    if (!target || !['http:', 'https:'].includes(target.protocol) || target.href !== target.origin + '/') {
      throw new Error('DEV_API_TARGET 应为后端 HTTP 或 HTTPS 地址')
    }
    config.server = {
      host: '127.0.0.1',
      port,
      strictPort: true,
      proxy: { '/api': target.origin },
    }
  }
  return config
})
