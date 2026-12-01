// Telas de apoio no Chromium (grupo 7): regiões do contrato de telas e WCAG 2.2 AA pelo axe-core.
import { expect, test, type Page } from '@playwright/test';

const axe = async (page: Page) => {
  const { default: AxeBuilder } = await import('@axe-core/playwright');
  const r = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']).analyze();
  return r.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`);
};

test('lista de painéis: tabela, novo painel em grade e acessibilidade', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/telas/index.html?tela=paineis');
  const tela = page.locator('[data-screen="dashboards-list"]');
  await expect(tela).toHaveAttribute('data-state', 'ready');
  const tabela = page.getByTestId('dashboards-table');
  await expect(tabela.locator('[data-dashboard]')).toHaveCount(3);
  await expect(tabela.locator('[data-dashboard="telao"]')).toContainText('Canvas livre');
  await expect(tabela.locator('[data-dashboard="vendas"]')).toContainText('home.gestor · Gestor comercial · qualquer');
  expect(await axe(page)).toEqual([]);

  await page.getByTestId('new-dashboard').click();
  const dialogo = page.getByTestId('new-dialog');
  await expect(dialogo).toBeVisible();
  await expect(dialogo.getByLabel(/Canvas livre/)).toBeDisabled();
  // Depois da animação de abertura: no meio dela, a opacidade derruba o contraste.
  await expect(page.locator('.mantine-Modal-content')).toHaveCSS('opacity', '1');
  expect(await axe(page)).toEqual([]);
  await dialogo.getByLabel('Nome').fill('Metas da equipe');
  await dialogo.getByRole('button', { name: 'Criar' }).click();
  await expect.poll(() => page.evaluate(() => (window as unknown as { abertos: string[] }).abertos)).toEqual(['novo']);
  expect(avisos).toEqual([]);
});
