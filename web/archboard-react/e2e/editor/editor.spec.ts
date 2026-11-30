// Casca do editor no Chromium (tarefas 1.2 a 1.4): regiões do contrato de telas, renomear com
// desfazer pelo teclado, salvamento automático com If-Match, breakpoint em edição e ajuda de atalhos.
import { expect, test } from '@playwright/test';

test('casca do editor com o painel da fase 1, sem erro no console', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  page.on('pageerror', (e) => avisos.push(e.message));
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  const tela = page.locator('[data-screen="designer-grid"]');
  await expect(tela).toHaveAttribute('data-state', 'ready');

  for (const id of ['designer-header', 'dashboard-name', 'undo', 'left-panel', 'canvas-grid', 'right-panel', 'designer-footer', 'open-publish', 'open-assistant']) {
    await expect(page.getByTestId(id), id).toBeVisible();
  }
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$ 1.284.300');
  await expect(page.getByTestId('designer-footer')).toContainText('9 widgets');

  // Renomear, salvar sozinho com If-Match e desfazer pelo teclado.
  await page.getByTestId('dashboard-name').click();
  await page.getByLabel('Nome do painel').fill('Vendas de novembro');
  await page.getByLabel('Nome do painel').press('Enter');
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  expect(await page.evaluate(() => (window as unknown as { gravacoes: string[] }).gravacoes)).toEqual(['"r1"']);
  await page.locator('body').click({ position: { x: 5, y: 5 } });
  await page.keyboard.press('Control+z');
  await expect(page.getByTestId('dashboard-name')).toHaveText('Vendas do mês');
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  expect(await page.evaluate(() => (window as unknown as { gravacoes: string[] }).gravacoes)).toEqual(['"r1"', '"r2"']);

  // Seleção e breakpoint em edição.
  await page.getByTestId('widget-gauge-meta').click();
  await expect(page.getByTestId('right-panel')).toContainText('gauge-meta');
  await page.getByText('Celular').click();
  await expect(page.getByTestId('editor-grid')).toHaveAttribute('data-breakpoint', 'xs');
  await expect(page.getByTestId('designer-footer')).toContainText('Breakpoint: xs');

  await page.keyboard.press('Escape');
  await page.keyboard.press('?');
  await expect(page.getByTestId('shortcuts-help')).toContainText('Salvar agora');

  expect(avisos).toEqual([]);
});

test('editor sem violações WCAG 2.2 AA (axe-core)', async ({ page }) => {
  const { default: AxeBuilder } = await import('@axe-core/playwright');
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  const r = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']).analyze();
  expect(r.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)).toEqual([]);
});

// Cenário: Novo widget — arrastar da biblioteca para a grade.
test('arrastar um cartão de KPI da biblioteca cria o widget com o tamanho padrão, selecionado', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  const grade = page.getByTestId('editor-grid');
  const caixa = (await grade.boundingBox())!;
  await page.getByTestId('library-kpi-card').dragTo(grade, { targetPosition: { x: caixa.width - 80, y: caixa.height - 20 } });
  await expect(page.getByTestId('widget-kpi-card-1')).toBeVisible();
  await expect(page.getByTestId('right-panel')).toContainText('kpi-card-1');
  await expect(page.getByTestId('designer-footer')).toContainText('10 widgets');
  // Tamanho padrão do cartão de KPI: 6 colunas por 6 linhas.
  const novo = (await page.locator('[data-cell="kpi-card-1"]').boundingBox())!;
  const existente = (await page.locator('[data-cell="kpi-faturamento"]').boundingBox())!;
  expect(Math.abs(novo.width - existente.width)).toBeLessThan(2);
  expect(Math.abs(novo.height - existente.height)).toBeLessThan(2);
});
