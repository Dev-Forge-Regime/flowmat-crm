import { defineConfig, devices } from '@playwright/test'

// The built screens on the real service and a throwaway Postgres, with only FlowMat made up (dev/fake-flowmat.mjs). The database is
// given by CRM_DB_URL, CRM_DB_USERNAME and CRM_DB_PASSWORD, and the service's jar by CRM_JAR (README "화면").
// It runs twice: with an ERP, and alone in a schema of its own (docs/adr/ADR-003).
const ports = { web: 4185, crm: 8185, aloneWeb: 4186, aloneCrm: 8186, flowMat: 8285 }
const database = process.env.CRM_DB_URL ?? ''
const service = (port: number, env: Record<string, string>) => ({
  command: `java -jar ${process.env.CRM_JAR ?? '../build/libs/flowmat-crm-0.0.1-SNAPSHOT.jar'}`, url: `http://127.0.0.1:${port}/actuator/health`,
  env: { CRM_PORT: String(port), FLOWMAT_API_BASE_URL: `http://127.0.0.1:${ports.flowMat}/api`, ...env },
})
const screens = (port: number, crm: number) => ({
  command: `npm run preview -- --host 127.0.0.1 --port ${port} --strictPort --bypass-lock`, port,
  env: { CRM_API_TARGET: `http://127.0.0.1:${crm}`, FLOWMAT_API_TARGET: `http://127.0.0.1:${ports.flowMat}` },
})

export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: !!process.env.CI,
  reporter: process.env.CI ? 'line' : 'list',
  use: { baseURL: `http://127.0.0.1:${ports.web}`, locale: 'ko-KR', timezoneId: 'Asia/Seoul', trace: 'retain-on-failure',
    // For a machine whose browser is not the one this Playwright downloads.
    launchOptions: { executablePath: process.env.E2E_CHROMIUM || undefined } },
  projects: [
    { name: '1280', use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 800 } } },
    { name: '390', use: { ...devices['Desktop Chrome'], viewport: { width: 390, height: 844 }, hasTouch: true } },
  ],
  webServer: [
    { command: 'node dev/fake-flowmat.mjs', port: ports.flowMat, env: { FAKE_FLOWMAT_PORT: String(ports.flowMat) } },
    service(ports.crm, { CRM_MASTER: 'erp' }),
    service(ports.aloneCrm, { CRM_MASTER: 'local', SPRING_FLYWAY_DEFAULT_SCHEMA: 'standalone',
      CRM_DB_URL: `${database}${database.includes('?') ? '&' : '?'}currentSchema=standalone` }),
    screens(ports.web, ports.crm),
    screens(ports.aloneWeb, ports.aloneCrm),
  ],
})
