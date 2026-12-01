// Motor do canvas livre no editor (add-free-canvas, grupo 2), no Chromium: gestos de ponteiro e teclado
// sobre o telão da fase 1 em rascunho (`?painel=telao`). Cada gesto é um passo de desfazer.
import { expect, test, type Page } from '@playwright/test';

type Caixa = { x: number; y: number; w: number; h: number; rotation: number; z: number };
type Doc = { widgets: { id: string; parent?: { id: string }; type: string; locked?: boolean; placement: Caixa }[] };

const abrir = async (page: Page) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html?painel=telao');
  await expect(page.locator('[data-screen="designer-canvas"]')).toHaveAttribute('data-state', 'ready');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
};

/** Ponto da janela para uma coordenada da tela do painel. */
const ponto = async (page: Page, x: number, y: number) => {
  const palco = page.getByTestId('canvas-stage');
  const zoom = Number(await palco.getAttribute('data-zoom'));
  const r = (await palco.boundingBox())!;
  return { x: r.x + x * zoom, y: r.y + y * zoom, zoom };
};

/** Documento gravado pelo salvamento automático (a página guarda o último). */
const gravado = async (page: Page): Promise<Doc> => {
  await expect(page.getByTestId('save-status')).toHaveAttribute('data-status', 'saved', { timeout: 5000 });
  return page.evaluate(() => (window as unknown as { documento: Doc }).documento);
};
const caixa = (doc: Doc, id: string) => doc.widgets.find((w) => w.id === id)!.placement;

/** Arrasta o centro do widget (coordenadas da tela) por (dx, dy) na tela, com tecla opcional. */
const arrastar = async (page: Page, de: { x: number; y: number }, dx: number, dy: number, tecla?: 'Alt') => {
  const a = await ponto(page, de.x, de.y);
  await page.mouse.move(a.x, a.y);
  if (tecla) await page.keyboard.down(tecla);
  await page.mouse.down();
  await page.mouse.move(a.x + dx * a.zoom, a.y + dy * a.zoom, { steps: 10 });
  const guias = await page.locator('[data-canvas-guia]').count();
  await page.mouse.up();
  if (tecla) await page.keyboard.up(tecla);
  return guias;
};

test('arrastar encaixa a 4 px da borda de outro, com guia; com Alt, sem encaixe; um passo de desfazer', async ({ page }) => {
  await abrir(page);
  // kpi-pedidos está em (504, 160); a borda esquerda do gauge-meta, em x = 968. Leva a borda esquerda do
  // kpi para x = 972 (4 px da borda do gauge): encaixa em 968.
  const guias = await arrastar(page, { x: 504 + 220, y: 160 + 110 }, 972 - 504, 500);
  expect(guias).toBeGreaterThan(0);
  expect(caixa(await gravado(page), 'kpi-pedidos').x).toBe(968);
  await page.getByTestId('undo').click();
  expect(caixa(await gravado(page), 'kpi-pedidos').x).toBe(504);

  // Cenário: Encaixe desligado — com Alt, para exatamente onde o ponteiro deixou.
  const semGuias = await arrastar(page, { x: 504 + 220, y: 160 + 110 }, 972 - 504, 500, 'Alt');
  expect(semGuias).toBe(0);
  expect(Math.abs(caixa(await gravado(page), 'kpi-pedidos').x - 972)).toBeLessThanOrEqual(1);
});

// Cenário: Passo de 10 pixels.
test('setas movem 1 px e Shift + setas 10 px, cada toque um passo de desfazer', async ({ page }) => {
  await abrir(page);
  const a = await ponto(page, 504 + 220, 160 + 110);
  await page.mouse.click(a.x, a.y);
  await page.keyboard.press('ArrowRight');
  await page.keyboard.press('Shift+ArrowRight');
  await page.keyboard.press('Shift+ArrowDown');
  const c = caixa(await gravado(page), 'kpi-pedidos');
  expect([c.x, c.y]).toEqual([504 + 11, 160 + 10]);
  await page.getByTestId('undo').click();
  expect(caixa(await gravado(page), 'kpi-pedidos').y).toBe(160);
});

test('seleção por área, agrupar (Ctrl/Cmd + G) e desagrupar voltam à mesma posição', async ({ page }) => {
  await abrir(page);
  // Área do fundo à esquerda (30, 140) até (950, 390): pega os dois KPIs.
  const de = await ponto(page, 20, 140);
  const ate = await ponto(page, 950, 390);
  await page.mouse.move(de.x, de.y);
  await page.mouse.down();
  await page.mouse.move(ate.x, ate.y, { steps: 6 });
  await expect(page.getByTestId('canvas-marquee')).toBeVisible();
  await page.mouse.up();
  await expect(page.locator('[data-canvas-selecao]')).toHaveCount(2);
  await page.keyboard.press('ControlOrMeta+g');
  let doc = await gravado(page);
  const grupo = doc.widgets.find((w) => w.type === 'group')!;
  expect(grupo.placement).toMatchObject({ x: 40, y: 160, w: 904, h: 220 });
  expect(doc.widgets.filter((w) => w.parent?.id === grupo.id).map((w) => w.id).sort()).toEqual(['kpi-faturamento', 'kpi-pedidos']);
  expect(caixa(doc, 'kpi-pedidos')).toMatchObject({ x: 464, y: 0 });
  await page.keyboard.press('ControlOrMeta+Shift+g');
  doc = await gravado(page);
  expect(doc.widgets.some((w) => w.type === 'group')).toBe(false);
  expect(caixa(doc, 'kpi-pedidos')).toMatchObject({ x: 504, y: 160 });
});

test('redimensionar pela alça e girar em passos de 15° com Shift', async ({ page }) => {
  await abrir(page);
  const a = await ponto(page, 504 + 220, 160 + 110);
  await page.mouse.click(a.x, a.y);
  // Alça do canto inferior direito, em (944, 380): puxa 100 px para a direita.
  const se = page.locator('[data-alca="se"]');
  const s = (await se.boundingBox())!;
  await page.mouse.move(s.x + s.width / 2, s.y + s.height / 2);
  await page.mouse.down();
  await page.mouse.move(s.x + s.width / 2 + 100 * a.zoom, s.y + s.height / 2, { steps: 6 });
  await page.mouse.up();
  let c = caixa(await gravado(page), 'kpi-pedidos');
  expect(Math.abs(c.w - 540)).toBeLessThanOrEqual(2);
  expect([c.x, c.y, c.h]).toEqual([504, 160, 220]);

  // Girar: alça acima do centro; o ponteiro à direita do centro dá 90°.
  const gira = page.locator('[data-alca="girar"]');
  const g = (await gira.boundingBox())!;
  const centro = await ponto(page, c.x + c.w / 2, c.y + c.h / 2);
  await page.mouse.move(g.x + g.width / 2, g.y + g.height / 2);
  await page.keyboard.down('Shift');
  await page.mouse.down();
  await page.mouse.move(centro.x + 200, centro.y + 20, { steps: 8 });
  await page.mouse.up();
  await page.keyboard.up('Shift');
  c = caixa(await gravado(page), 'kpi-pedidos');
  expect(c.rotation % 15).toBe(0);
  expect(c.rotation).toBe(90);
});

test('ordem de camadas pelo teclado', async ({ page }) => {
  await abrir(page);
  const a = await ponto(page, 40 + 220, 160 + 110);
  await page.mouse.click(a.x, a.y);
  await page.keyboard.press('ControlOrMeta+]');
  const doc = await gravado(page);
  const zs = doc.widgets.filter((w) => !w.parent).map((w) => w.placement.z!);
  expect(caixa(doc, 'kpi-faturamento').z).toBe(Math.max(...zs));
});

// Cenário: Camada bloqueada — o clique não seleciona; a lista de camadas continua selecionando.
test('camada bloqueada não é selecionada pelo clique no canvas', async ({ page }) => {
  await abrir(page);
  // Bloqueia pela lista de camadas.
  await page.getByRole('tab', { name: 'Camadas' }).click();
  await page.getByRole('button', { name: 'Bloquear Faturamento', exact: true }).click();
  const a = await ponto(page, 40 + 220, 160 + 110);
  await page.mouse.click(a.x, a.y);
  await expect(page.locator('[data-canvas-selecao]')).toHaveCount(0);
  await page.getByTestId('canvas-layers').getByText('Faturamento', { exact: true }).click();
  await expect(page.locator('[data-canvas-selecao]')).toHaveCount(1);
});

test('zoom pelo rodapé e com Ctrl/Cmd + roda', async ({ page }) => {
  await abrir(page);
  const zoomInicial = Number(await page.getByTestId('canvas-stage').getAttribute('data-zoom'));
  await page.getByRole('button', { name: 'Aumentar o zoom' }).click();
  expect(Number(await page.getByTestId('canvas-stage').getAttribute('data-zoom'))).toBeCloseTo(zoomInicial + 0.1, 2);
  const a = await ponto(page, 960, 540);
  await page.mouse.move(a.x, a.y);
  await page.keyboard.down('Control');
  await page.mouse.wheel(0, -200);
  await page.keyboard.up('Control');
  await expect.poll(async () => Number(await page.getByTestId('canvas-stage').getAttribute('data-zoom'))).toBeGreaterThan(zoomInicial + 0.1);
});

test('organizar pelo painel direito: alinhar e distribuir', async ({ page }) => {
  await abrir(page);
  // Seleciona os dois KPIs e o gauge pela área.
  const de = await ponto(page, 20, 140);
  const ate = await ponto(page, 1400, 390);
  await page.mouse.move(de.x, de.y);
  await page.mouse.down();
  await page.mouse.move(ate.x, ate.y, { steps: 6 });
  await page.mouse.up();
  await expect(page.locator('[data-canvas-selecao]')).toHaveCount(3);
  await page.getByTestId('canvas-alinhar-bottom').click();
  let doc = await gravado(page);
  const fundos = ['kpi-faturamento', 'kpi-pedidos', 'gauge-meta'].map((id) => caixa(doc, id).y + caixa(doc, id).h);
  expect(new Set(fundos).size).toBe(1);
  await page.getByTestId('canvas-distribuir-h').click();
  doc = await gravado(page);
  const [a, b, c] = ['kpi-faturamento', 'kpi-pedidos', 'gauge-meta'].map((id) => caixa(doc, id));
  expect(Math.abs((b!.x - (a!.x + a!.w)) - (c!.x - (b!.x + b!.w)))).toBeLessThanOrEqual(1);
});

test('tela designer-canvas sem violações WCAG 2.2 AA (axe-core)', async ({ page }) => {
  const { default: AxeBuilder } = await import('@axe-core/playwright');
  await abrir(page);
  const a = await ponto(page, 504 + 220, 160 + 110);
  await page.mouse.click(a.x, a.y);
  await expect(page.getByTestId('canvas-organizar')).toBeVisible();
  const r = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'])
.analyze();
  expect(r.violations.map((v) => `${v.id}: ${v.nodes.map((n) => n.target.join(' ')).join(', ')}`)).toEqual([]);
});

// Contrato de telas, designer-canvas: canvas-header, canvas-layers, canvas-stage, canvas-props, prop-x, prop-y, widget-{id}.
test('tela designer-canvas tem as regiões do contrato; X e Y no painel direito movem o widget', async ({ page }) => {
  await abrir(page);
  for (const id of ['canvas-header', 'canvas-stage', 'canvas-props', 'widget-kpi-faturamento']) await expect(page.getByTestId(id), id).toBeVisible();
  await page.getByRole('tab', { name: 'Camadas' }).click();
  await expect(page.getByTestId('canvas-layers')).toBeVisible();
  // Camadas em ordem de empilhamento: o de z maior primeiro.
  const ordem = await page.getByTestId('canvas-layers').locator('[data-layer]').evaluateAll((ns) => ns.map((n) => n.getAttribute('data-layer')));
  // No telao.json, o gauge-meta tem o maior z (6) e o kpi-faturamento, o menor (1).
  expect([ordem[0], ordem.at(-1)]).toEqual(['gauge-meta', 'kpi-faturamento']);
  const a = await ponto(page, 504 + 220, 160 + 110);
  await page.mouse.click(a.x, a.y);
  const x = page.getByTestId('prop-x');
  await expect(x).toHaveValue('504');
  await expect(page.getByTestId('prop-y')).toHaveValue('160');
  await x.fill('600');
  await x.press('Enter');
  expect(caixa(await gravado(page), 'kpi-pedidos').x).toBe(600);
});

// Cenário: Grade para canvas (conversão explícita, um passo de desfazer).
test('converter um painel em grade para canvas e desfazer', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await expect(page.locator('[data-screen="designer-grid"]')).toHaveAttribute('data-state', 'ready');
  await page.getByTestId('convert-to-canvas').click();
  await expect(page.locator('[data-screen="designer-canvas"]')).toBeVisible();
  const doc = await gravado(page) as unknown as { layout: { mode: string; width: number }; widgets: { id: string; placement: Caixa }[] };
  expect(doc.layout).toMatchObject({ mode: 'canvas', width: 1920 });
  expect(doc.widgets.find((w) => w.id === 'kpi-faturamento')!.placement).toMatchObject({ x: 13, y: 13 });
  await page.getByTestId('undo').click();
  await expect(page.locator('[data-screen="designer-grid"]')).toBeVisible();
});
