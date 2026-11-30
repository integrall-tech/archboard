import { defineConfig, devices } from '@playwright/test';

// E2E e visual do pacote. As páginas de teste ficam em e2e/ e são servidas pelo Vite.
export default defineConfig({
  testDir: 'e2e',
  testMatch: '**/*.spec.ts',
  fullyParallel: true,
  reporter: process.env.CI ? 'github' : 'list',
  use: { baseURL: 'http://localhost:5179', trace: 'retain-on-failure' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    command: 'vite --config e2e/vite.config.ts',
    url: 'http://localhost:5179/grade/index.html',
    reuseExistingServer: !process.env.CI,
  },
});
