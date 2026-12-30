import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// 开发期把 /api 代理到 Spring Boot（8080）；Maven 构建时输出到 start 的 classes，由 Spring Boot 托管静态资源。
export default defineConfig({
  plugins: [react()],
  server: { host: '127.0.0.1', proxy: { '/api': 'http://127.0.0.1:8080' } },
  build: { outDir: '../start/target/classes/static', emptyOutDir: true },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    css: false,
  },
})
