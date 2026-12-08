// Tarefa 6.3: acessibilidade do visualizador com o painel da fase 1. Regras WCAG 2.2 A e AA do axe-core
// (inclui contraste) nos dois temas, em computador e celular, e navegação por teclado.
import { expect, test, type Page } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

async function abrir(page: Page, tema: 'light' | 'dark', largura = 1280) {
  await page.clock.setFixedTime(new Date(2026, 10, 29, 10, 0, 0));
  await page.setViewportSize({ width: largura, height: 900 });
  await page.goto(`/fase1/index.html?tema=${tema}`);
  for (const id of ['kpi-faturamento', 'chart-por-dia', 'ranking-vendedores', 'gauge-meta']) {
    await expect(page.getByTestId(`widget-${id}`)).toHaveAttribute('data-state', 'ready');
  }
}

for (const tema of ['light', 'dark'] as const) {
  for (const largura of [1280, 390]) {
    test(`axe sem violações WCAG 2.2 AA (${tema}, ${largura} px)`, async ({ page }) => {
      await abrir(page, tema, largura);
      const r = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']).analyze();
      expect(r.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)).toEqual([]);
    });
  }
}

test('teclado: filtros na ordem, troca de filial e seleção no ranking com foco visível', async ({ page }) => {
  await abrir(page, 'light');
  const filtros = page.getByTestId('viewer-filters');

  await page.keyboard.press('Tab');
  await expect(filtros.getByLabel('Período')).toBeFocused();
  await page.keyboard.press('Tab');
  await expect(filtros.getByLabel('Filial')).toBeFocused();

  // Abre a lista com a seta e escolhe Londrina (fator 0,42 do protótipo: 1.284.300 × 0,42 = 539.406).
  await page.keyboard.press('ArrowDown');
  const londrina = page.getByRole('option', { name: 'Londrina' });
  await expect(londrina).toBeVisible();
  // Desce até Londrina ficar destacada, sem contar teclas: conforme o tempo de abertura da lista, a primeira seta já
  // destaca uma opção ou não, e a contagem fixa caía em Maringá.
  for (let i = 0; i < 10 && (await londrina.getAttribute('data-combobox-selected')) === null; i++) {
    await page.keyboard.press('ArrowDown');
  }
  await expect(londrina).toHaveAttribute('data-combobox-selected');
  await page.keyboard.press('Enter');
  await expect(filtros.getByLabel('Filial')).toHaveValue('Londrina');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('539.406');

  // Avança até a primeira linha do ranking e a seleciona com Enter.
  const primeira = page.getByTestId('ranking-vendedores').getByRole('row').first();
  for (let i = 0; i < 40 && !(await primeira.evaluate((el) => el === document.activeElement)); i++) await page.keyboard.press('Tab');
  await expect(primeira).toBeFocused();
  const contorno = await primeira.evaluate((el) => getComputedStyle(el).outlineStyle);
  expect(contorno).not.toBe('none');
  await page.keyboard.press('Enter');
  await expect(page.getByTestId('ultimo-evento')).toHaveText(JSON.stringify({ id: 'ranking-vendedores', nome: 'select', dados: { field: 'vendedor', value: 'Ana Prado' } }));
});
