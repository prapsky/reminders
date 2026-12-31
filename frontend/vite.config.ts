import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

export default defineConfig({
  plugins: [react()],
  // The server's CSP is default-src 'self', which blocks the data: URLs Vite makes for small files.
  build: { assetsInlineLimit: 0 },
  // `vite preview` uses this proxy too.
  server: { proxy: { '/api': 'http://localhost:8080' } },
  test: { environment: 'jsdom', setupFiles: './src/test-setup.ts' },
})
