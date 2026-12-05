// Telas de exemplo do site de documentação (ADR-029, item 3): as páginas de exemplo do pacote, com os dados do
// protótipo (prototype/fixtures.json). Não é teste: grava as imagens em site/static/img/telas.
// Uso: npm run capturas (depois de qualquer mudança visível nas telas).
import { expect, test, type Page } from '@playwright/test';
import { fileURLToPath } from 'node:url';

const DESTINO = fileURLToPath(new URL('../../../../site/static/img/telas/', import.meta.url));
/** Sem dica nem foco aberto na imagem: tira o foco e afasta o ponteiro antes de gravar. */
async function salvar(page: Page, nome: string, inteira = false) {
  await page.evaluate(() => (document.activeElement as HTMLElement | null)?.blur());
  await page.mouse.move(1, 1);
  await page.waitForTimeout(400);
  await page.screenshot({ path: `${DESTINO}${nome}.png`, fullPage: inteira });
}

test.describe.configure({ mode: 'serial' });

test('visualizador e telão', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/fase1/index.html');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.waitForTimeout(800);
  await salvar(page, 'visualizador');
  await page.goto('/fase1/index.html?tema=dark');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.waitForTimeout(800);
  await salvar(page, 'visualizador-escuro');
  await page.setViewportSize({ width: 1600, height: 900 });
  await page.goto('/fase1/index.html?painel=telao');
  await page.waitForTimeout(1500);
  await salvar(page, 'telao');
});

test('editor em grade, canvas e blueprint', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.waitForTimeout(800);
  await salvar(page, 'editor-grade');

  await page.goto('/editor/index.html?painel=telao');
  await expect(page.locator('[data-screen="designer-canvas"]')).toHaveAttribute('data-state', 'ready');
  await page.waitForTimeout(1200);
  await salvar(page, 'editor-canvas');

  await page.goto('/editor/index.html?painel=blueprint');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await page.getByTestId('open-blueprint').click();
  await expect(page.getByTestId('blueprint-canvas')).toBeVisible();
  await page.waitForTimeout(800);
  await salvar(page, 'editor-blueprint');
});

test('assistente de IA com rascunho', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.getByTestId('open-assistant').click();
  const gaveta = page.getByTestId('assistant');
  await gaveta.getByLabel('Pedido ao assistente').fill('Adicione um medidor com o atingimento da meta do mês');
  await page.getByTestId('assistant-send').click();
  await expect(gaveta.getByTestId('assistant-draft')).toBeVisible();
  await page.waitForTimeout(800);
  await salvar(page, 'assistente-rascunho');
});

test('telas de apoio', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 760 });
  for (const [tela, nome] of [['paineis', 'lista-de-paineis'], ['datasets', 'datasets'], ['parametros', 'parametros'],
    ['templates', 'templates-e-pacotes'], ['usuarios', 'usuarios-e-papeis']] as const) {
    await page.goto(`/telas/index.html?tela=${tela}`);
    await expect(page.locator('[data-screen][data-state="ready"]')).toBeVisible();
    await page.waitForTimeout(500);
    await salvar(page, nome, true);
  }
  await page.goto('/telas/index.html?tela=templates');
  await expect(page.locator('[data-screen="templates"]')).toHaveAttribute('data-state', 'ready');
  await page.locator('input[type="file"]').setInputFiles({ name: 'paineis-homologacao.zip', mimeType: 'application/zip', buffer: Buffer.from('PK') });
  await expect(page.getByTestId('import-report')).toBeVisible();
  await expect(page.locator('.mantine-Modal-content')).toHaveCSS('opacity', '1');
  await salvar(page, 'relatorio-de-importacao');
});
