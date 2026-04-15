import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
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
      }
    }
  }
})
