import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  build: {
    target: 'es2022'
  },
  server: {
    port: 5173,
    proxy: {
      // Forward /api calls to the Scala backend during dev
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      // Forward /bot-api calls to the Python bot microservice
      '/bot-api': {
        target: 'http://localhost:8090',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/bot-api/, '')
      },
      // Forward /puzzle-api calls to the puzzle microservice
      '/puzzle-api': {
        target: 'http://localhost:8091',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/puzzle-api/, '')
      },
      // Forward /openings-api calls to the openings microservice
      '/openings-api': {
        target: 'http://localhost:8092',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/openings-api/, '')
      },
      // Forward /dashboard-api calls to the dashboard microservice
      '/dashboard-api': {
        target: 'http://localhost:8093',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/dashboard-api/, '')
      },
      // Forward /spark-api calls to the Spark analytics microservice
      '/spark-api': {
        target: 'http://localhost:8094',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/spark-api/, '')
      }
    }
  }
})
