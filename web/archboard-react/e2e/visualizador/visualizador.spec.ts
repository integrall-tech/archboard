// Visualizador no Chromium: grade por breakpoint, celular e chamadas compartilhadas (spec viewer).
import { expect, test, type Page } from '@playwright/test';

const widget = (id: string, rotulo: string, lg: object, dataset = 'vendas.total', extra: object = {}) =>
  ({ id, type: 'linhas', typeVersion: 1, props: { rotulo }, placement: { lg }, data: { dataset, params: { filial: '{{filial}}' } }, ...extra });

const painel = {
  schemaVersion: 1, name: 'Vendas',
  layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: { lg: 1200, md: 996, sm: 768, xs: 480 } },
  variables: [{ key: 'filial', type: 'string', default: 'todas' }],
  widgets: [
    widget('w1', 'a', { x: 0, y: 0, w: 12, h: 6 }),
    widget('w2', 'b', { x: 12, y: 0, w: 12, h: 6 }),
    widget('w3', 'c', { x: 0, y: 6, w: 24, h: 8 }, 'metas'),
  ],
};

const comFiltros = {
  ...painel,
  variables: [
    { key: 'filial', type: 'string', default: 'todas', source: 'url', label: 'Filial',
      options: [{ value: 'todas', label: 'Todas as filiais' }, { value: 'mga', label: 'Maringá' }, { value: 'ldb', label: 'Londrina' }] },
    { key: 'periodo', type: 'dateRange', default: 'thisMonth', label: 'Período' },
  ],
  filters: [
    { id: 'f1', variable: 'periodo', targets: ['w1', 'w2', 'w3'] },
    { id: 'f2', variable: 'filial', targets: ['w1', 'w2'] },
  ],
  widgets: [
    { ...widget('w1', 'a', { x: 0, y: 0, w: 12, h: 6 }), data: { dataset: 'vendas.total', params: { filial: '{{filial}}', periodo: '{{periodo}}' } } },
    { ...widget('w2', 'b', { x: 12, y: 0, w: 12, h: 6 }), data: { dataset: 'vendas.por-dia', params: { filial: '{{filial}}', periodo: '{{periodo}}' } } },
    { ...widget('w3', 'c', { x: 0, y: 6, w: 24, h: 8 }, 'metas'), data: { dataset: 'metas', params: { periodo: '{{periodo}}' } } },
  ],
};

async function api(page: Page) {
  const dados: Record<string, unknown>[] = [];
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  page.on('pageerror', (e) => avisos.push(e.message));
  await page.route('**/api/archboard/v1/releases/*', (r) => r.fulfill({
    json: { id: r.request().url().split('/').pop(), dashboardId: 'd1', number: 3, datasets: [], targets: [], publishedAt: 'x', publishedBy: 'u',
      document: r.request().url().endsWith('/filtros') ? comFiltros : painel },
  }));
  await page.route('**/api/archboard/v1/settings/viewer', (r) => r.fulfill({ json: { 'export.image.enabled': false, 'mobile.offline-cache': true } }));
  await page.route('**/api/archboard/v1/data', async (r) => {
    const corpo = r.request().postDataJSON();
    dados.push(corpo);
    expect(r.request().headers().authorization).toBe('Bearer tk');
    await r.fulfill({ json: { fields: [{ field: 'v' }], rows: [{ v: corpo.params?.filial ?? corpo.dataset }], meta: { cached: false, truncated: false, generatedAt: 'x' } } });
  });
  return { dados, avisos };
}

const caixa = async (page: Page, id: string, raiz = page.locator('body')) => {
  const el = raiz.getByTestId(`widget-${id}`);
  await expect(el).toHaveAttribute('data-state', 'ready');
  await expect.poll(() => el.evaluate((n) => n.closest('.react-grid-item')!.getAnimations().length)).toBe(0);
  // A célula da grade (o cartão, com borda) é que tem a posição e o tamanho do layout.
  return (await el.locator('xpath=ancestor::*[contains(@class,"react-grid-item")][1]').boundingBox())!;
};

test('computador: posições do lg, uma chamada por dataset e parâmetros, sem aviso no console', async ({ page }) => {
  const { dados, avisos } = await api(page);
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/visualizador/index.html');
  await expect(page.locator('[data-screen="viewer"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('viewer-grid')).toHaveAttribute('data-breakpoint', 'lg');

  const [a, b, c] = [await caixa(page, 'w1'), await caixa(page, 'w2'), await caixa(page, 'w3')];
  expect(Math.abs(a.y - b.y)).toBeLessThan(1);
  expect(b.x).toBeGreaterThan(a.x + a.width);
  expect(c.y).toBeGreaterThan(a.y + a.height);
  expect(Math.round(a.height)).toBe(6 * 16 + 5 * 8);
  await expect(page.getByTestId('conteudo-a')).toContainText('a: todas');
  await expect(page.getByTestId('conteudo-b')).toContainText('b: todas');

  // StrictMode monta duas vezes; o que conta é uma chamada por (dataset, parâmetros) que ficou valendo.
  const chaves = new Set(dados.map((d) => JSON.stringify([d.dataset, d.params])));
  expect(chaves.size).toBe(2);
  expect(dados.filter((d) => d.dataset === 'vendas.total').length).toBeLessThanOrEqual(2);
  expect(dados[0]).toMatchObject({ releaseId: 'r1', widgetId: 'w1', params: { filial: 'todas' } });
  expect(avisos).toEqual([]);
});

// Cenário: Tela de celular.
test('celular: abaixo do xs, uma coluna na ordem de leitura do layout maior', async ({ page }) => {
  const { avisos } = await api(page);
  await page.setViewportSize({ width: 400, height: 900 });
  await page.goto('/visualizador/index.html');
  await expect(page.getByTestId('viewer-grid')).toHaveAttribute('data-breakpoint', 'stack');
  const [a, b, c] = [await caixa(page, 'w1'), await caixa(page, 'w2'), await caixa(page, 'w3')];
  expect(Math.round(a.x)).toBe(Math.round(b.x));
  expect(Math.round(b.x)).toBe(Math.round(c.x));
  expect(b.y).toBeGreaterThan(a.y + a.height - 1);
  expect(c.y).toBeGreaterThan(b.y + b.height - 1);
  expect(a.width).toBeGreaterThan(350);
  expect(avisos).toEqual([]);
});

test('tablet: md deriva do lg, e redimensionar a janela troca o breakpoint sem recarregar', async ({ page }) => {
  const { dados } = await api(page);
  await page.setViewportSize({ width: 1000, height: 900 });
  await page.goto('/visualizador/index.html');
  await expect(page.getByTestId('viewer-grid')).toHaveAttribute('data-breakpoint', 'md');
  const a = await caixa(page, 'w1');
  const b = await caixa(page, 'w2');
  expect(b.x).toBeGreaterThan(a.x + a.width);
  const antes = dados.length;
  await page.setViewportSize({ width: 420, height: 900 });
  await expect(page.getByTestId('viewer-grid')).toHaveAttribute('data-breakpoint', 'stack');
  expect(dados.length).toBe(antes);
});

// Cenário: Duas instâncias na mesma página.
test('duas instâncias na mesma página, cada uma com a própria publicação', async ({ page }) => {
  const { dados } = await api(page);
  await page.setViewportSize({ width: 1280, height: 1600 });
  await page.goto('/visualizador/index.html?release=r1&segundo=r2');
  await expect(page.getByTestId('segundo').getByTestId('widget-w1')).toHaveAttribute('data-state', 'ready');
  expect(new Set(dados.map((d) => d.releaseId))).toEqual(new Set(['r1', 'r2']));
});

// Cenário: Trocar a filial; cenário: Link com filial.
test('barra de filtros: período pelo preset, filial pela URL e troca que recarrega só quem usa', async ({ page }) => {
  await page.clock.setFixedTime(new Date(2026, 10, 29, 10, 0));
  const { dados, avisos } = await api(page);
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/visualizador/index.html?release=filtros&v.filial=mga');
  await expect(page.getByTestId('conteudo-a')).toContainText('a: mga');

  const filtros = page.getByTestId('viewer-filters');
  await expect(filtros.getByLabel('Período')).toHaveValue('Este mês');
  await expect(filtros.getByLabel('Filial')).toHaveValue('Maringá');
  expect(dados.find((d) => d.dataset === 'metas')!.params).toEqual({ periodo: { inicio: '2026-11-01', fim: '2026-11-30' } });

  const antes = dados.length;
  await filtros.getByLabel('Filial').click();
  await page.getByRole('option', { name: 'Londrina' }).click();
  await expect(page.getByTestId('conteudo-a')).toContainText('a: ldb');
  await expect(page.getByTestId('conteudo-b')).toContainText('b: ldb');
  const novas = dados.slice(antes);
  expect(novas.map((d) => d.dataset).sort()).toEqual(['vendas.por-dia', 'vendas.total']);

  await filtros.getByLabel('Período').click();
  await page.getByRole('option', { name: 'Outubro de 2026' }).click();
  await expect.poll(() => dados.filter((d) => d.dataset === 'metas').length).toBe(2);
  expect(dados.filter((d) => d.dataset === 'metas').at(-1)!.params).toEqual({ periodo: { inicio: '2026-10-01', fim: '2026-10-31' } });
  await expect(filtros.getByLabel('Período')).toHaveValue('Outubro de 2026');
  expect(avisos).toEqual([]);
});
