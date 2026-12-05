import { defineConfig, devices } from '@playwright/test';

// E2E e visual do pacote. As páginas de teste ficam em e2e/ e são servidas pelo Vite.
export default defineConfig({
  testDir: 'e2e',
  testMatch: '**/*.spec.ts',
  fullyParallel: true,
  reporter: process.env.CI ? 'github' : 'list',
  use: { baseURL: 'http://localhost:5179', trace: 'retain-on-failure' },
  // O teste visual (e2e/visual) compara imagens do Chromium no Linux: roda no projeto "visual", no job
  // "Teste visual" do CI ou em npm run e2e:visual:docker, na mesma imagem do Playwright.
  snapshotPathTemplate: '{testDir}/visual/__screenshots__/{arg}-{platform}{ext}',
  projects: [
    { name: 'chromium', use: { ...devices['Desktop Chrome'] }, testIgnore: ['visual/**', 'capturas/**', '**/desempenho.spec.ts'] },
    // Tempo de quadro (spec canvas-layout, "Desempenho com muitos widgets"): roda sozinho, depois dos outros,
    // para não dividir a CPU com outro processo do Playwright durante a medição.
    { name: 'desempenho', use: { ...devices['Desktop Chrome'] }, testMatch: '**/desempenho.spec.ts', dependencies: ['chromium'] },
    { name: 'visual', use: { ...devices['Desktop Chrome'] }, testMatch: 'visual/**/*.spec.ts' },
    // Telas do site de documentação (ADR-029): npm run capturas.
    { name: 'capturas', use: { ...devices['Desktop Chrome'] }, testMatch: 'capturas/**/*.spec.ts' },
  ],
  webServer: {
    command: 'vite --config e2e/vite.config.ts',
    url: 'http://localhost:5179/grade/index.html',
    reuseExistingServer: !process.env.CI,
  },
});
