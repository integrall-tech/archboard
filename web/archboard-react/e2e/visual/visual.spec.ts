// Tarefa 6.1: teste visual de cada widget do catálogo nos dois temas. As imagens de referência são do
// Chromium no Linux da imagem do Playwright, a mesma do job "Teste visual" do CI; para gerar ou
// atualizar: npm run e2e:visual:docker -- --update-snapshots.
import { expect, test } from '@playwright/test';

for (const tema of ['light', 'dark'] as const) {
  test(`cada widget do catálogo, tema ${tema}`, async ({ page }) => {
    // Relógio fixo (date-time) e movimento reduzido: ECharts sem animação, letreiro parado.
    await page.clock.setFixedTime(new Date(2026, 10, 29, 14, 5, 0));
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.setViewportSize({ width: 1340, height: 900 });
    await page.goto(`/visual/index.html?tema=${tema}`);
    const total = Number(await page.locator('[data-catalogo]').getAttribute('data-catalogo'));
    await expect(page.locator('[data-testid^="sem-amostra-"]')).toHaveCount(0);
    const amostras = page.locator('[data-testid^="amostra-"]');
    await expect(amostras).toHaveCount(total);
    for (const id of await amostras.evaluateAll((els) => els.map((e) => e.getAttribute('data-testid')!))) {
      const el = page.getByTestId(id);
      await el.scrollIntoViewIfNeeded();
      await expect(el.locator('[data-state]').first()).toHaveAttribute('data-state', 'ready');
      await expect(el).toHaveScreenshot(`${id.replace('amostra-', '')}-${tema}.png`, { maxDiffPixels: 20 });
    }
  });
}
