import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

const crm = process.env.CRM_API_TARGET ?? 'http://127.0.0.1:8081'
const flowMat = process.env.FLOWMAT_API_TARGET ?? 'http://127.0.0.1:8080'

// One origin, as in the cutover (docs/adr/ADR-001 decision 4, step 6): the CRM's own paths go to this repository's service, which
// has no /api prefix, and everything else under /api is FlowMat's. `vite preview` uses the same proxy.
const proxy = {
  '^/api/(crm-|opportunities)': { target: crm, rewrite: (path: string) => path.replace(/^\/api/, '') },
  '/api': { target: flowMat, changeOrigin: true },
}

export default defineConfig({
  // Where the screens live. FlowMat's own take / of the origin they share, so there these are built for a path such as /crm/.
  base: process.env.CRM_WEB_BASE ?? '/',
  plugins: [react()],
  server: { port: 5175, proxy },
  preview: { port: 4175, proxy },
  test: { environment: 'node', include: ['src/**/*.test.ts'] },
})
