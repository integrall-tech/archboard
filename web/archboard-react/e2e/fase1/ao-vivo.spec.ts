// Tempo real no navegador (add-http-and-stream-datasets, 6.5): o contador "Pedidos hoje" muda sozinho pelo canal
// SSE do servidor, com o indicador ao vivo, e o navegador não fala com nenhum broker.
import { expect, test } from '@playwright/test';

test('contador "Pedidos hoje" atualizado pelo canal de tempo real, com indicador ao vivo', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  const pedidos: string[] = [];
  page.on('request', (r) => pedidos.push(r.url()));
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/fase1/index.html?painel=ao-vivo');
  const contador = page.getByTestId('widget-pedidos-hoje');
  await expect(contador).toContainText('3.412');
  await expect(contador.locator('[data-live="connected"]')).toHaveAttribute('aria-label', 'Ao vivo');
  // Um segundo depois, o número já é outro.
  await expect(contador).not.toContainText('3.412', { timeout: 5000 });
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  expect(pedidos.some((u) => /mqtt|:1883|:8883|wss?:\/\//.test(u))).toBe(false);
  expect(avisos).toEqual([]);
});
