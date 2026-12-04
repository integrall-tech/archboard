// Assistente no Chromium (add-design-assistant, 5.4): pedido → rascunho por cima do painel → aceitar → desfazer,
// com a gaveta do contrato de telas (`assistant`, `draft-accept`) e acessibilidade com a gaveta e o rascunho na tela.
import { expect, test, type Page } from '@playwright/test';

async function abrir(page: Page) {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
}

async function pedir(page: Page, texto: string) {
  await page.getByTestId('open-assistant').click();
  const gaveta = page.getByTestId('assistant');
  await expect(gaveta).toBeVisible();
  await gaveta.getByLabel('Pedido ao assistente').fill(texto);
  await page.getByTestId('assistant-send').click();
  await expect(gaveta.getByTestId('assistant-draft')).toBeVisible();
  return gaveta;
}

const ids = (page: Page) => page.evaluate(() =>
  ((window as unknown as { documento?: { widgets: { id: string }[] } }).documento?.widgets ?? []).map((w) => w.id));

test('pedido vira rascunho por cima do painel; aceitar aplica num passo só, e desfazer volta', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  page.on('pageerror', (e) => avisos.push(e.message));
  await abrir(page);
  const gaveta = await pedir(page, 'Adicione um medidor com o atingimento da meta do mês');

  await expect(gaveta).toContainText('Encontrei o dataset metas.supervisor.');
  await expect(gaveta).toContainText('Proponho um medidor com o atingimento da meta.');
  await expect(gaveta.getByTestId('assistant-draft')).toContainText('Medidor da meta do mês');
  // Camada de rascunho: o medidor aparece marcado como novo, e nada foi gravado.
  const novo = page.locator('[data-cell="novo-1"]');
  await expect(novo).toHaveAttribute('data-draft', 'added');
  await expect(novo).toContainText('Novo');
  expect(await ids(page)).not.toContain('gauge-1');

  await gaveta.getByTestId('draft-accept').click();
  await expect(page.locator('[data-cell="gauge-1"]')).toBeVisible();
  await expect(page.locator('[data-cell][data-draft]')).toHaveCount(0);
  await expect(gaveta).toContainText('Aplicado. A alteração entrou como um passo de desfazer.');
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  expect(await ids(page)).toContain('gauge-1');
  expect(await page.evaluate(() => (window as unknown as { decisoes: unknown[] }).decisoes)).toEqual([{ decision: 'accepted' }]);

  // Um desfazer volta o painel a como estava antes de aceitar.
  await page.getByTestId('undo').click();
  await expect(page.locator('[data-cell="gauge-1"]')).toHaveCount(0);
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  expect(await ids(page)).not.toContain('gauge-1');
  expect(avisos).toEqual([]);
});

test('descartar deixa o painel como estava', async ({ page }) => {
  await abrir(page);
  const gaveta = await pedir(page, 'Adicione um medidor');
  await gaveta.getByTestId('draft-discard').click();
  await expect(page.locator('[data-cell="novo-1"]')).toHaveCount(0);
  await expect(gaveta).toContainText('Descartado. O painel ficou como estava.');
  expect(await page.evaluate(() => (window as unknown as { decisoes: unknown[] }).decisoes)).toEqual([{ decision: 'discarded' }]);
  expect(await page.evaluate(() => (window as unknown as { gravacoes: string[] }).gravacoes)).toEqual([]);
});

test('gaveta e rascunho sem violações WCAG 2.2 AA (axe-core)', async ({ page }) => {
  const { default: AxeBuilder } = await import('@axe-core/playwright');
  await abrir(page);
  await pedir(page, 'Adicione um medidor');
  const r = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']).analyze();
  expect(r.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)).toEqual([]);
});
