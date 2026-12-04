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
  await expect(tabela.locator('[data-dashboard]')).toHaveCount(4);
  await expect(tabela.locator('[data-dashboard="p2"]')).toContainText('Canvas livre');
  await expect(tabela.locator('[data-dashboard="p1"]')).toContainText('home.gestor · Gestor comercial · qualquer');
  expect(await axe(page)).toEqual([]);

  await page.getByTestId('new-dashboard').click();
  const dialogo = page.getByTestId('new-dialog');
  await expect(dialogo).toBeVisible();
  await expect(dialogo.getByLabel(/Canvas livre/)).toBeEnabled();
  // Depois da animação de abertura: no meio dela, a opacidade derruba o contraste.
  await expect(page.locator('.mantine-Modal-content')).toHaveCSS('opacity', '1');
  expect(await axe(page)).toEqual([]);
  await dialogo.getByLabel('Nome').fill('Metas da equipe');
  await dialogo.getByRole('button', { name: 'Criar' }).click();
  await expect.poll(() => page.evaluate(() => (window as unknown as { abertos: string[] }).abertos)).toEqual(['novo']);
  expect(avisos).toEqual([]);
});

test('datasets: tabela, detalhe, formulário e conexões, com acessibilidade', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/telas/index.html?tela=datasets');
  await expect(page.locator('[data-screen="datasets"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('datasets-table').locator('[data-dataset]')).toHaveCount(7);
  await page.getByTestId('datasets-table').getByRole('button', { name: 'vendas.por-familia' }).click();
  await expect(page.getByTestId('dataset-detail')).toContainText('familia · dimension');
  expect(await axe(page)).toEqual([]);

  await page.getByTestId('edit-dataset').click();
  await expect(page.getByTestId('dataset-form')).toBeVisible();
  expect(await axe(page)).toEqual([]);
  await page.getByTestId('save-dataset').click();
  await expect(page.getByTestId('dataset-form')).toHaveCount(0);
  expect(await page.evaluate(() => (window as unknown as { gravados: { key: string }[] }).gravados.map((g) => g.key))).toEqual(['vendas.por-familia']);

  await page.getByRole('tab', { name: 'Conexões' }).click();
  await expect(page.getByTestId('connections-table')).toContainText('jdbc:postgresql://erp/aurora');
  await page.getByTestId('new-connection').click();
  await expect(page.getByTestId('connection-form')).toBeVisible();
  expect(await axe(page)).toEqual([]);
  expect(avisos).toEqual([]);
});

test('parâmetros do tenant: grupos do catálogo, gravar e acessibilidade', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/telas/index.html?tela=parametros');
  await expect(page.locator('[data-screen="tenant-settings"]')).toHaveAttribute('data-state', 'ready');
  const grupos = page.getByTestId('settings-groups');
  await expect(grupos.locator('[data-group]')).toHaveCount(4);
  await expect(page.getByTestId('setting-data.timeout')).toContainText('Alterado pelo tenant');
  await expect(page.getByTestId('setting-data.max-rows')).toContainText('teto da instalação: 50000');
  expect(await axe(page)).toEqual([]);

  const exportar = page.getByTestId('setting-export.image.enabled');
  await exportar.getByRole('switch').click({ force: true });
  await exportar.getByRole('button', { name: /^Salvar/ }).click();
  await expect(exportar).toContainText('Gravado.');
  expect(await page.evaluate(() => (window as unknown as { gravados: unknown[] }).gravados)).toEqual([{ key: 'export.image.enabled', value: false }]);
  expect(await axe(page)).toEqual([]);
  expect(avisos).toEqual([]);
});

// O formulário de dataset é longo: rola o painel da direita, e não a página.
test('datasets: o detalhe rola por dentro e a página não se alonga', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/telas/index.html?tela=datasets');
  await expect(page.locator('[data-screen="datasets"]')).toHaveAttribute('data-state', 'ready');
  await page.getByTestId('datasets-table').getByRole('button', { name: 'vendas.por-familia' }).click();
  await page.getByTestId('edit-dataset').click();
  await expect(page.getByTestId('dataset-form')).toBeVisible();
  const medidas = await page.evaluate(() => {
    const d = document.querySelector('[data-testid="dataset-detail"]') as HTMLElement;
    const r = d.getBoundingClientRect();
    return { pagina: document.documentElement.scrollHeight, janela: innerHeight, conteudo: d.scrollHeight, visivel: d.clientHeight, fundo: r.bottom };
  });
  expect(medidas.conteudo, 'o formulário é maior que o painel').toBeGreaterThan(medidas.visivel);
  expect(medidas.fundo).toBeLessThanOrEqual(medidas.janela);
  expect(medidas.pagina, 'a página não rola').toBeLessThanOrEqual(medidas.janela);
  // O botão de gravar, no fim do formulário, chega rolando o painel.
  await page.getByTestId('save-dataset').scrollIntoViewIfNeeded();
  await expect(page.getByTestId('save-dataset')).toBeInViewport();
});

// Contrato de telas, `templates`: cartões com os dados do protótipo e o relatório ao aplicar (RFC-004, seção 4).
test('templates: cartões, datasets ausentes, aplicar com relatório e acessibilidade', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/telas/index.html?tela=templates');
  await expect(page.locator('[data-screen="templates"]')).toHaveAttribute('data-state', 'ready');
  const cards = page.getByTestId('template-cards').getByTestId('template-card');
  await expect(cards).toHaveCount(4);
  await expect(cards.nth(0)).toContainText('Visão do gestor comercial');
  await expect(cards.nth(0)).toContainText('Todos os datasets presentes');
  await expect(cards.nth(1)).toContainText('1 dataset(s) ausente(s)');
  await expect(cards.nth(2)).toContainText('Canvas livre · 7 widgets');
  await expect(cards.nth(3)).toContainText('2 dataset(s) ausente(s)');
  expect(await axe(page)).toEqual([]);

  await page.getByRole('button', { name: 'Aplicar o template Diretoria semanal' }).click();
  const relatorio = page.getByTestId('template-report');
  await expect(relatorio).toBeVisible();
  await expect(relatorio.getByTestId('template-missing')).toContainText('ausente.4.2');
  await expect(page.locator('.mantine-Modal-content')).toHaveCSS('opacity', '1');
  expect(await axe(page)).toEqual([]);
  await page.getByTestId('template-open').click();
  await expect.poll(() => page.evaluate(() => (window as unknown as { abertos: string[] }).abertos)).toEqual(['do-template']);
  expect(avisos).toEqual([]);
});

// Contrato de telas, `open-import` e `import-report`, com fixtures.pacote do protótipo (RFC-004, seção 5).
test('pacotes: análise com relatório, escolha no conflito, importação e acessibilidade', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/telas/index.html?tela=templates');
  await expect(page.locator('[data-screen="templates"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('open-import')).toBeVisible();
  await page.locator('input[type="file"]').setInputFiles({ name: 'paineis-homologacao.zip', mimeType: 'application/zip', buffer: Buffer.from('PK') });
  const relatorio = page.getByTestId('import-report');
  await expect(relatorio).toBeVisible();
  await expect(relatorio).toContainText('paineis-homologacao.zip');
  await expect(relatorio.locator('[data-import-dashboard="novo-1"]')).toContainText('Cobertura de clientes');
  await expect(relatorio.locator('[data-import-dashboard="conflito-1"]')).toContainText('Conflito com "Vendas do mês"');
  await expect(relatorio.getByTestId('import-missing')).toContainText('clientes.cobertura');
  await expect(relatorio.getByTestId('import-migrations')).toHaveText('0 migração(ões) de formato');
  await expect(page.locator('.mantine-Modal-content')).toHaveCSS('opacity', '1');
  expect(await axe(page)).toEqual([]);
  await relatorio.getByTestId('import-confirm').click();
  await expect(page.getByTestId('import-result')).toContainText('2 painel(éis) criado(s)');
  await expect.poll(() => page.evaluate(() => (window as unknown as { importacoes: string[] }).importacoes))
    .toEqual(['/packages/import?choice=conflito-1%3Acopy']);
  expect(avisos).toEqual([]);
});

// "Usuários e papéis", só leitura (ADR-027, item 6).
test('usuários e papéis: escopo resolvido e papéis reconhecidos, com acessibilidade', async ({ page }) => {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/telas/index.html?tela=usuarios');
  await expect(page.locator('[data-screen="users-roles"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('me')).toContainText('ana.souza');
  await expect(page.locator('[data-role="DASH_PUBLISHER"]')).toContainText('Sim');
  await expect(page.locator('[data-role="PLATFORM_ADMIN"]')).toContainText('—');
  expect(await axe(page)).toEqual([]);
  expect(avisos).toEqual([]);
});
