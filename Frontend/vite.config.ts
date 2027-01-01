import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import path from 'node:path'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': path.resolve(__dirname, './src') },
  },
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      // The real API Gateway. Only used once auth is wired to Keycloak.
      '/api': { target: 'http://localhost:8083', changeOrigin: true },
      '/tsh-housing': { target: 'http://localhost:9000', changeOrigin: true },
    },
  },
})
