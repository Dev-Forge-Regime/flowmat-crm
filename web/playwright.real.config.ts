import { defineConfig, devices } from '@playwright/test'

/** Against a real FlowMat; scripts/with-real-flowmat.sh starts everything and runs it. Not in CI: it builds FlowMat. */
export default defineConfig({
  testDir: './e2e-real',
  workers: 1,
  timeout: 90_000,
  reporter: 'list',
  use: {
    ...devices['Desktop Chrome'], baseURL: process.env.REAL_ORIGIN, locale: 'en-US', timezoneId: 'Asia/Seoul', trace: 'off',
    launchOptions: { executablePath: process.env.E2E_CHROMIUM || undefined },
  },
})
