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
  // Com um widget selecionado: o formulário do painel direito.
  await page.getByTestId('widget-kpi-faturamento').click();
  await expect(page.getByTestId('widget-form')).toBeVisible();
  const r2 = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']).analyze();
  expect(r2.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)).toEqual([]);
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

type Doc = { widgets: { id: string; placement: Record<string, { x: number; y: number; w: number; h: number }> }[] };
const salvo = (page: import('@playwright/test').Page) => page.evaluate(() => (window as unknown as { documento: Doc }).documento);
const pronto = async (page: import('@playwright/test').Page) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
};
const posicao = async (page: import('@playwright/test').Page, id: string) => {
  const salvoAgora = await salvo(page);
  return salvoAgora.widgets.find((w) => w.id === id)!.placement;
};
const gesto = async (page: import('@playwright/test').Page, de: { x: number; y: number }, para: { x: number; y: number }) => {
  await page.mouse.move(de.x, de.y);
  await page.mouse.down();
  await page.mouse.move(de.x + 5, de.y + 5, { steps: 2 });
  await page.mouse.move(para.x, para.y, { steps: 12 });
  await page.mouse.up();
};

test('arrastar move o widget e compacta; o comando grava só o lg e desfazer volta', async ({ page }) => {
  await pronto(page);
  await page.locator('[data-cell="gauge-meta"]').scrollIntoViewIfNeeded();
  const g = (await page.locator('[data-cell="gauge-meta"]').boundingBox())!;
  const grade = (await page.getByTestId('editor-grid').boundingBox())!;
  // Leva o medidor (lg x=0, y=34) para a direita da mesma linha.
  await gesto(page, { x: g.x + g.width / 2, y: g.y + 30 }, { x: grade.x + grade.width * 0.75, y: g.y + 30 });
  await expect(page.getByTestId('save-status')).not.toHaveAttribute('data-status', 'saved');
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  const lg = (await posicao(page, 'gauge-meta')).lg!;
  expect(lg.x).toBeGreaterThan(8);
  expect(Object.keys(await posicao(page, 'gauge-meta'))).toEqual(['lg']);
  await page.getByTestId('undo').click();
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  expect((await posicao(page, 'gauge-meta')).lg).toEqual({ x: 0, y: 34, w: 8, h: 12 });
});

// Cenário: Tamanho mínimo.
test('reduzir abaixo do tamanho mínimo para no mínimo da definição', async ({ page }) => {
  await pronto(page);
  const c = (await page.locator('[data-cell="kpi-faturamento"]').boundingBox())!;
  await gesto(page, { x: c.x + c.width - 6, y: c.y + c.height - 6 }, { x: c.x + 10, y: c.y + 10 });
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  // Mínimo do cartão de KPI: 3 colunas por 4 linhas.
  expect((await posicao(page, 'kpi-faturamento')).lg).toMatchObject({ w: 3, h: 4 });
});

// Cenário: Ajuste só no celular; e redefinir a partir de outro.
test('com o breakpoint Celular, mover grava só o xs; redefinir copia do Computador', async ({ page }) => {
  await pronto(page);
  await page.getByText('Celular').click();
  await expect(page.getByTestId('editor-grid')).toHaveAttribute('data-breakpoint', 'xs');
  // Leva os pedidos para a direita, na mesma linha (a compactação vertical desfaria um movimento para baixo).
  await page.locator('[data-cell="kpi-pedidos"]').scrollIntoViewIfNeeded();
  const c = (await page.locator('[data-cell="kpi-pedidos"]').boundingBox())!;
  const grade = (await page.getByTestId('editor-grid').boundingBox())!;
  await gesto(page, { x: c.x + 20, y: c.y + 20 }, { x: grade.x + grade.width - 30, y: c.y + 20 });
  await expect(page.getByTestId('save-status')).not.toHaveAttribute('data-status', 'saved');
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  const p = await posicao(page, 'kpi-pedidos');
  expect(p.lg).toEqual({ x: 6, y: 0, w: 6, h: 6 });
  expect(p.xs).toBeDefined();

  await page.getByTestId('reset-breakpoint').click();
  await page.getByRole('menuitem', { name: 'Celular a partir de Computador' }).click();
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  expect((await posicao(page, 'kpi-pedidos')).xs).toEqual({ x: 6, y: 0, w: 6, h: 6 });
});

// Cenário: Widget numa aba (spec designer, "Widgets de estrutura no editor").
test('soltar um cartão de KPI na aba Vendas grava o pai e o slot; ele só aparece nessa aba', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html?painel=estruturas');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  const aba = page.getByTestId('children-abas-vendas');
  await expect(aba.getByTestId('kpi-faturamento')).toContainText('R$');
  const caixa = (await aba.boundingBox())!;
  await page.getByTestId('library-kpi-card').dragTo(aba, { targetPosition: { x: caixa.width - 60, y: 20 } });
  await expect(aba.getByTestId('widget-kpi-card-1')).toBeVisible();
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  const novo = (await salvo(page)).widgets.find((w) => w.id === 'kpi-card-1') as unknown as { parent: unknown };
  expect(novo.parent).toEqual({ id: 'abas', slot: 'vendas' });

  await page.getByRole('tab', { name: 'Metas' }).click();
  await expect(page.getByTestId('widget-kpi-card-1')).toHaveCount(0);
  await expect(page.getByTestId('gauge-meta')).toContainText('86,8%');
});

test('pré-visualizar roda o visualizador sobre o rascunho: a barra de filtros recalcula os valores', async ({ page }) => {
  await pronto(page);
  await page.getByRole('button', { name: 'Pré-visualizar' }).click();
  const previa = page.getByTestId('editor-preview');
  await expect(previa.getByTestId('kpi-faturamento')).toContainText('R$ 1.284.300');
  await previa.getByTestId('viewer-filters').getByLabel('Filial').click();
  await page.getByRole('option', { name: 'Maringá' }).click();
  // 1.284.300 × 0,58 (fator da filial no protótipo).
  await expect(previa.getByTestId('kpi-faturamento')).toContainText('R$ 744.894');
  await page.getByRole('button', { name: 'Pré-visualizar' }).click();
  await expect(page.getByTestId('editor-grid')).toBeVisible();
});

// Cenário: Sem diretório — o diálogo aceita papel e slot digitados e publica com esse destino.
test('publicar: valida, aceita destino digitado sem diretório e passa no axe-core', async ({ page }) => {
  const { default: AxeBuilder } = await import('@axe-core/playwright');
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await page.getByTestId('open-publish').click();
  const destinos = page.getByTestId('publish-targets');
  await expect(destinos).toBeVisible();
  await destinos.getByLabel('Papel').fill('supervisor');
  await destinos.getByLabel('Slot').fill('home.supervisor');
  await expect(page.locator('.mantine-Modal-content')).toHaveCSS('opacity', '1');
  const r = await new AxeBuilder({ page }).include('[data-testid="publish-dialog"]').withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']).analyze();
  expect(r.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)).toEqual([]);
  await page.getByTestId('confirm-publish').click();
  await expect(page.getByTestId('publish-dialog')).toContainText('Publicado como publicação 1.');
  expect(await page.evaluate(() => (window as unknown as { publicacoes: unknown[] }).publicacoes))
    .toEqual([{ targets: [{ slot: 'home.supervisor', role: 'supervisor', userId: null }] }]);
});

test('diálogos do editor sem violações WCAG 2.2 AA (axe-core)', async ({ page }) => {
  const { default: AxeBuilder } = await import('@axe-core/playwright');
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  for (const [botao, regiao] of [['open-filters', 'filters-manager'], ['open-history', 'versions'], ['open-publish', 'publish-targets']] as const) {
    await page.getByTestId(botao).click();
    await expect(page.getByTestId(regiao)).toBeVisible();
    await expect(page.locator('.mantine-Modal-content')).toHaveCSS('opacity', '1');
    const r = await new AxeBuilder({ page }).include('.mantine-Modal-content').withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa']).analyze();
    expect(r.violations.map((v) => `${botao} ${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)).toEqual([]);
    await page.getByRole('button', { name: 'Fechar' }).first().click();
    await expect(page.locator('.mantine-Modal-content')).toHaveCount(0);
  }
});

test('exportar do editor gera o PNG da prancha', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.getByTestId('widget-kpi-faturamento').click();
  const download = page.waitForEvent('download');
  await page.getByTestId('export-image').click();
  const arquivo = await download;
  expect(arquivo.suggestedFilename()).toMatch(/^vendas-do-mes-\d{4}-\d{2}-\d{2}\.png$/);
  const png = Buffer.concat(await (await arquivo.createReadStream()).toArray());
  expect(png.subarray(1, 4).toString()).toBe('PNG');
});

// A grade do visualizador é o bloco que contém os itens absolutos: dentro de um contêiner com rolagem (a
// prévia do editor, um painel do hospedeiro), os widgets ficam recortados e rolam, sem cobrir o rodapé.
test('pré-visualizar num painel alto: a grade rola dentro da prancha e não cobre o rodapé', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 910 });
  await page.goto('/editor/index.html');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.getByRole('button', { name: 'Pré-visualizar' }).click();
  await expect(page.getByTestId('editor-preview').getByTestId('kpi-faturamento')).toContainText('R$');
  const rodape = await page.getByTestId('designer-footer').boundingBox();
  const noRodape = await page.evaluate(([x, y]) => document.elementFromPoint(x!, y!)?.closest('[data-testid]')?.getAttribute('data-testid'),
    [900, rodape!.y + rodape!.height / 2]);
  expect(noRodape).toBe('designer-footer');
  const pai = await page.getByTestId('viewer-grid').locator('.react-grid-item').first().evaluate((n) => (n as HTMLElement).offsetParent?.getAttribute('data-testid'));
  expect(pai).toBe('viewer-grid');
});

// Cenário: Dica no botão de publicar — no ponteiro e no foco do teclado.
test('barra só com ícones: dica no ponteiro e no foco do teclado', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  const publicar = page.getByRole('button', { name: 'Publicar' });
  await publicar.hover();
  await expect(page.getByRole('tooltip')).toHaveText('Publicar');
  await page.mouse.move(5, 500);
  await expect(page.getByRole('tooltip')).toHaveCount(0);
  await page.getByRole('button', { name: 'Histórico' }).focus();
  await expect(page.getByRole('tooltip')).toHaveText('Histórico');
});

// Tarefa 5.4 (ADR-024, item 6): link de exibição criado pela publicação, com o endereço mostrado uma vez, e
// o mesmo endereço abre o telão.
test('link de exibição: criar pelo histórico e abrir o telão', async ({ page }) => {
  await page.goto('/editor/index.html?painel=telao');
  await page.getByTestId('open-publish').click();
  await page.getByTestId('publish-targets').getByLabel('Slot').fill('home');
  await page.getByTestId('confirm-publish').click();
  await page.getByTestId('publish-dialog').getByRole('button', { name: 'Fechar' }).click();
  await page.getByTestId('open-history').click();
  await page.getByRole('tab', { name: 'Publicações' }).click();
  await page.getByRole('button', { name: 'Links de exibição da publicação 1' }).click();
  const dialogo = page.getByTestId('display-links');
  await dialogo.getByLabel('Nome', { exact: true }).fill('TV da sala');
  await dialogo.getByRole('button', { name: 'Adicionar atributo' }).click();
  await dialogo.getByLabel('Atributo', { exact: true }).fill('vendedorId');
  await dialogo.getByLabel('Valor', { exact: true }).fill('42');
  await page.getByTestId('create-display-link').click();
  const endereco = await page.getByTestId('display-link-url').inputValue();
  expect(endereco).toMatch(/\/exibicao\/index\.html#t=demo$/);
  await expect(dialogo.locator('[data-display-link="l1"]')).toContainText('vendedorId = 42');
  await page.goto(endereco);
  await expect(page.locator('[data-screen="display"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  expect(new URL(page.url()).hash).toBe('');
});
