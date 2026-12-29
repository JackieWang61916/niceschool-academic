import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

// Keep the original URLs, cookies and browser Origin. Only Vite assets stay local.
export default defineConfig(({ mode, command, isPreview }) => {
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  const target = env.VITE_BACKEND_URL || 'http://127.0.0.1:8080'
  return {
    base: command === 'build' || isPreview ? '/static/ui/' : '/',
    build: {
      rollupOptions: {
        output: {
          manualChunks(id) {
            if (id.includes('/node_modules/zrender/')) return 'chart-renderer'
          },
        },
      },
    },
    plugins: [
      vue(),
      Components({ dts: false, resolvers: [ElementPlusResolver({ importStyle: mode === 'test' ? false : 'css' })] }),
    ],
    server: {
      host: '127.0.0.1',
      port: 5173,
      proxy: {
        '^/(?!$|[?#]|@|src/|assets/|img/|static/ui/|node_modules/|index\\.html|favicon\\.ico)': { target, changeOrigin: false },
      },
    },
  }
})
