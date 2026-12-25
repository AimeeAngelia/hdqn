import { resolve } from 'node:path'
import { defineConfig, type Plugin } from 'vite'
import react from '@vitejs/plugin-react'

const API_TARGET = process.env.VITE_API_TARGET || 'http://127.0.0.1:8080'

function appSpaFallback(): Plugin {
  return {
    name: 'hdqn-app-spa-fallback',
    configureServer(server) {
      server.middlewares.use((req, res, next) => {
        if (req.method !== 'GET' || !req.url) {
          next()
          return
        }
        const [pathname, search] = req.url.split('?')
        if (pathname === '/app') {
          res.statusCode = 301
          res.setHeader('Location', search ? `/app/?${search}` : '/app/')
          res.end()
          return
        }
        if (
          pathname.startsWith('/app/') &&
          pathname !== '/app/index.html' &&
          !pathname.startsWith('/app/@') &&
          !pathname.includes('.')
        ) {
          req.url = '/app/index.html'
        }
        next()
      })
    },
  }
}

export default defineConfig({
  base: process.env.VITE_BASE || '/',
  plugins: [react(), appSpaFallback()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: API_TARGET,
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    chunkSizeWarningLimit: 1800,
    rollupOptions: {
      input: {
        portal: resolve(__dirname, 'index.html'),
        app: resolve(__dirname, 'app/index.html'),
      },
      output: {
        manualChunks: {
          react: ['react', 'react-dom', 'react-router-dom'],
          antd: ['antd', '@ant-design/icons'],
          echarts: ['echarts'],
          xlsx: ['xlsx'],
        },
      },
    },
  },
})
