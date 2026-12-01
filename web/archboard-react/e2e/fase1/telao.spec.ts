// Canvas livre no visualizador (add-free-canvas, grupo 1): a tela de 1920 x 1080 escalada pela largura, com
// os widgets em pixels, os mesmos dados da fase 1 e o fundo em gradiente.
import { expect, test } from '@playwright/test';

test('telão em canvas: escala pela largura, posições em pixels e dados', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/fase1/index.html?painel=telao');
  const tela = page.getByTestId('viewer-grid');
  await expect(tela).toHaveAttribute('data-mode', 'canvas');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$ 1.284.300');
  await expect(page.getByTestId('ranking-vendedores')).toContainText('Ana Prado');
  // A tela de 1920 px cabe na largura da janela, sem distorção: a proporção 16:9 fica.
  const caixa = (await tela.boundingBox())!;
  expect(Math.abs(caixa.width / caixa.height - 1920 / 1080)).toBeLessThan(0.01);
  // Posição: o KPI de faturamento está em (40, 160) da tela, na escala da largura.
  const s = caixa.width / 1920;
  const kpi = (await page.locator('[data-canvas-item="kpi-faturamento"]').boundingBox())!;
  expect(Math.abs(kpi.x - (caixa.x + 40 * s))).toBeLessThan(2);
  expect(Math.abs(kpi.y - (caixa.y + 160 * s))).toBeLessThan(2);
  expect(Math.abs(kpi.width - 440 * s)).toBeLessThan(2);
  // Fundo em gradiente na tela fixa.
  expect(await page.locator('[data-canvas-stage]').evaluate((n) => getComputedStyle(n).backgroundImage)).toContain('linear-gradient');
  await expect(page.getByTestId('viewer-fullscreen')).toBeVisible();
  expect(avisos).toEqual([]);
});
