import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './e2e',
  use: {
    baseURL: 'http://localhost:80',
    headless: true
  },
  webServer: {
    command: 'npm run dev -- --host 127.0.0.1 --port 80',
    url: 'http://127.0.0.1:80',
    reuseExistingServer: true,
    timeout: 120000
  }
})

