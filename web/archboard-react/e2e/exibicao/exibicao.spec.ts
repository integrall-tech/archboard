// Exibição de telão pelo link (ADR-024; tarefa 5.3): tela da janela inteira, token só no cabeçalho e aviso
// de acesso encerrado.
import { expect, test } from '@playwright/test';

test('telão pelo link ocupa a janela, sem filtros, com os dados do protótipo', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  await page.setViewportSize({ width: 1600, height: 900 });
  await page.goto('/exibicao/index.html#t=demo');
  await expect(page.locator('[data-screen="display"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$ 1.284.300');
  await expect(page.getByTestId('ranking-vendedores')).toContainText('Ana Prado');
  await expect(page.getByTestId('viewer-filters')).toHaveCount(0);
  // contain: a tela de 16:9 inteira dentro da janela, centrada na largura.
  const t = await page.evaluate(() => {
    const r = document.querySelector('[data-canvas-stage]')!.getBoundingClientRect();
    return { x: r.x, y: r.y, w: r.width, h: r.height, iw: innerWidth, ih: innerHeight, rolagem: document.documentElement.scrollHeight };
  });
  expect(Math.abs(t.h - t.ih)).toBeLessThan(2);
  expect(Math.abs(t.w / t.h - 1920 / 1080)).toBeLessThan(0.01);
  expect(Math.abs(t.x - (t.iw - t.w) / 2)).toBeLessThan(2);
  expect(t.rolagem).toBeLessThanOrEqual(t.ih);
  expect(avisos).toEqual([]);
});

test('link revogado mostra o aviso de acesso encerrado', async ({ page }) => {
  await page.goto('/exibicao/index.html#t=revogado');
  await expect(page.getByTestId('display-ended')).toContainText('Acesso encerrado');
  await expect(page.getByTestId('display-ended')).toContainText('revogado');
  await expect(page.getByTestId('display-stage')).toHaveCount(0);
});
