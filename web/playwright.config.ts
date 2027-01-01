import { defineConfig, devices } from '@playwright/test'

// The built screens on the real service and a throwaway Postgres, with only FlowMat made up (dev/fake-flowmat.mjs). The database is
// given by CRM_DB_URL, CRM_DB_USERNAME and CRM_DB_PASSWORD, and the service's jar by CRM_JAR (README "화면").
const ports = { web: 4185, crm: 8185, flowMat: 8285 }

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
    { command: `java -jar ${process.env.CRM_JAR ?? '../build/libs/flowmat-crm-0.0.1-SNAPSHOT.jar'}`, url: `http://127.0.0.1:${ports.crm}/actuator/health`,
      env: { CRM_PORT: String(ports.crm), FLOWMAT_API_BASE_URL: `http://127.0.0.1:${ports.flowMat}/api` } },
    { command: `npm run preview -- --host 127.0.0.1 --port ${ports.web} --strictPort`, port: ports.web,
      env: { CRM_API_TARGET: `http://127.0.0.1:${ports.crm}`, FLOWMAT_API_TARGET: `http://127.0.0.1:${ports.flowMat}` } },
  ],
})
