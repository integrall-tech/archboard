// Widgets de estrutura no Chromium (ADR-022; spec viewer, "Widgets de estrutura"): grade interna pela
// largura do pai, abas sem nova chamada de dados, contêiner e carrossel.
import { expect, test } from '@playwright/test';

test('abas, contêiner e carrossel com os widgets do catálogo, sem erro no console', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  let dados = 0;
  page.on('request', (r) => { if (r.url().endsWith('/data')) dados++; });
  await page.clock.setFixedTime(new Date(2026, 10, 29, 10, 0, 0));
  await page.setViewportSize({ width: 1280, height: 1000 });
  await page.goto('/fase1/index.html?painel=estruturas');
  await expect(page.locator('[data-screen="viewer"]')).toHaveAttribute('data-state', 'ready');

  // Aba Vendas: os dois KPIs lado a lado na grade interna, e o gráfico embaixo.
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$ 1.284.300');
  const fat = (await page.getByTestId('widget-kpi-faturamento').boundingBox())!;
  const ped = (await page.getByTestId('widget-kpi-pedidos').boundingBox())!;
  expect(Math.abs(fat.y - ped.y)).toBeLessThan(2);
  expect(ped.x).toBeGreaterThan(fat.x + fat.width);
  await expect(page.getByTestId('gauge-meta')).toHaveCount(0);

  const chamadas = dados;
  await page.getByRole('tab', { name: 'Metas' }).click();
  await expect(page.getByTestId('gauge-meta')).toContainText('86,8%');
  await expect(page.getByTestId('kpi-faturamento')).toHaveCount(0);
  await page.getByRole('tab', { name: 'Vendas' }).click();
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$ 1.284.300');
  expect(dados).toBe(chamadas);

  // Contêiner com título e o ranking dentro.
  await expect(page.getByTestId('caixa')).toContainText('Ranking');
  await expect(page.getByTestId('ranking-vendedores').getByRole('row')).toHaveCount(6);

  // Carrossel: troca manual pelas setas.
  await expect(page.getByTestId('chart-por-familia')).toBeVisible();
  await page.getByRole('button', { name: 'Próxima página' }).click();
  await expect(page.getByTestId('kpi-ticket')).toContainText('R$ 376,41');

  expect(avisos).toEqual([]);
});
