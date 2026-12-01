// Tarefa 6.2: o visualizador com os dados de prototype/fixtures.json confere os valores do contrato de
// telas (docs/prototipo/contrato-de-telas.md, "Conteúdo dos widgets").
import { expect, test, type Page } from '@playwright/test';

const espaco = (s: string | null) => (s ?? '').replace(/[  ]/g, ' ').replace(/\s+/g, ' ').trim();

async function abrir(page: Page, tema: 'light' | 'dark', largura = 1280) {
  const avisos: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') avisos.push(m.text()); });
  page.on('pageerror', (e) => avisos.push(e.message));
  await page.clock.setFixedTime(new Date(2026, 10, 29, 10, 0, 0));
  await page.setViewportSize({ width: largura, height: 900 });
  await page.goto(`/fase1/index.html?tema=${tema}`);
  await expect(page.locator('[data-screen="viewer"]')).toHaveAttribute('data-state', 'ready');
  for (const id of ['kpi-faturamento', 'chart-por-dia', 'chart-por-familia', 'ranking-vendedores', 'metas-supervisor', 'gauge-meta']) {
    await expect(page.getByTestId(`widget-${id}`)).toHaveAttribute('data-state', 'ready');
  }
  return avisos;
}

const texto = async (page: Page, id: string) => espaco(await page.getByTestId(id).textContent());

for (const tema of ['light', 'dark'] as const) {
  test(`fase 1 (${tema}): valores do contrato de telas, sem erro nem aviso no console`, async ({ page }) => {
    const avisos = await abrir(page, tema);
    await expect(page.locator('[data-scheme]')).toHaveAttribute('data-scheme', tema);

    expect(await texto(page, 'kpi-faturamento')).toContain('R$ 1.284.300');
    expect(await texto(page, 'kpi-faturamento')).toContain('▲ 8,4% vs. outubro');
    expect(await texto(page, 'kpi-pedidos')).toContain('3.412');
    expect(await texto(page, 'kpi-pedidos')).toContain('▲ 5,1%');
    expect(await texto(page, 'kpi-ticket')).toContain('R$ 376,41');
    expect(await texto(page, 'kpi-ticket')).toContain('▲ 3,1%');
    expect(await texto(page, 'kpi-positivacao')).toContain('71%');
    expect(await texto(page, 'kpi-positivacao')).toContain('▼ 1,8 p.p.');

    // chart-por-dia: 14 pontos, dias 15 a 28, pico de R$ 61 mil.
    const dia = page.getByTestId('chart-por-dia').getByRole('img');
    expect(espaco(await dia.getAttribute('aria-label'))).toBe('Faturamento por dia: 14 itens; maior valor R$ 61.300, menor R$ 28.400.');
    const eixo = await page.getByTestId('chart-por-dia').locator('svg text').allTextContents();
    expect(eixo).toContain('15');
    expect(eixo).toContain('28');

    // chart-por-familia: Bebidas 34%, Frios 23%, Mercearia 21%, Limpeza 12%, Congelados 10%.
    const fatias = (await page.getByTestId('chart-por-familia').locator('svg text').allTextContents()).map(espaco);
    for (const f of ['Bebidas 34%', 'Frios 23%', 'Mercearia 21%', 'Limpeza 12%', 'Congelados 10%']) expect(fatias).toContain(f);

    // ranking-vendedores: 6 linhas, de Ana Prado (R$ 184 mil) a Fábio Lins (R$ 119 mil).
    const linhas = page.getByTestId('ranking-vendedores').getByRole('row');
    await expect(linhas).toHaveCount(6);
    const primeira = await linhas.first().getByRole('cell').allTextContents();
    expect(primeira.map(espaco).filter(Boolean)).toEqual(['1', 'Ana Prado', 'R$ 184 mil']);
    expect(espaco(await linhas.last().textContent())).toContain('Fábio Lins');
    expect(espaco(await linhas.last().textContent())).toContain('R$ 119 mil');

    // metas-supervisor: Norte 86%, Sul 95%, Oeste 77%, Centro 91%.
    const metas = (await page.getByTestId('metas-supervisor').locator('svg text').allTextContents()).map(espaco);
    for (const m of ['Equipe Norte', 'Equipe Sul', 'Equipe Oeste', 'Equipe Centro', '86%', '95%', '77%', '91%']) expect(metas).toContain(m);

    // gauge-meta: 86,8% da meta de R$ 1.480.000.
    expect(await texto(page, 'gauge-meta')).toContain('86,8%');
    expect(await texto(page, 'gauge-meta')).toContain('da meta de R$ 1.480.000');

    expect(avisos).toEqual([]);
  });
}

test('fase 1 no celular: uma coluna, na ordem de leitura, com os mesmos valores', async ({ page }) => {
  const avisos = await abrir(page, 'light', 390);
  // Abaixo do xs (480 px), uma coluna (STACK).
  await expect(page.getByTestId('viewer-grid')).toHaveAttribute('data-breakpoint', 'stack');
  const ids = ['kpi-faturamento', 'kpi-pedidos', 'kpi-ticket', 'kpi-positivacao', 'chart-por-dia', 'chart-por-familia', 'ranking-vendedores', 'metas-supervisor', 'gauge-meta'];
  await expect.poll(() => page.locator('.react-grid-item').evaluateAll((els) => els.every((e) => e.getAnimations().length === 0))).toBe(true);
  const ys = [];
  for (const id of ids) ys.push((await page.getByTestId(`widget-${id}`).boundingBox())!.y);
  expect([...ys].sort((a, b) => a - b)).toEqual(ys);
  expect(await texto(page, 'kpi-faturamento')).toContain('R$ 1.284.300');
  expect(avisos).toEqual([]);
});

test('trocar a filial recalcula os valores pela filial (fator do protótipo)', async ({ page }) => {
  await abrir(page, 'light');
  await page.getByTestId('viewer-filters').getByLabel('Filial').click();
  await page.getByRole('option', { name: 'Maringá' }).click();
  // 1.284.300 × 0,58 = 744.894.
  await expect.poll(() => texto(page, 'kpi-faturamento')).toContain('R$ 744.894');
});

test('exportar o painel publicado como PNG, com export.image.enabled ligado', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/fase1/index.html?exportar=1');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$ 1.284.300');
  const download = page.waitForEvent('download');
  await page.getByTestId('export-image').click();
  const arquivo = await download;
  expect(arquivo.suggestedFilename()).toMatch(/\.png$/);
  const bytes = await (await arquivo.createReadStream()).toArray();
  const png = Buffer.concat(bytes);
  // Assinatura PNG e um tamanho de imagem de verdade (o painel inteiro, em 2x).
  expect(png.subarray(1, 4).toString()).toBe('PNG');
  expect(png.length).toBeGreaterThan(50_000);
});

test('sem export.image.enabled, o visualizador não oferece exportar', async ({ page }) => {
  await page.goto('/fase1/index.html');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await expect(page.getByTestId('export-image')).toHaveCount(0);
});
