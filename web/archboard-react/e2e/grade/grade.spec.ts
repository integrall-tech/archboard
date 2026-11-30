// Spike da tarefa 1.2: react-grid-layout 2.3.0 + React 19 + Mantine 9, em StrictMode, no Chromium.
import { expect, test, type Page } from '@playwright/test';

const avisos = (page: Page) => {
  const lista: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') lista.push(m.text()); });
  page.on('pageerror', (e) => lista.push(e.message));
  return lista;
};

// A grade anima as mudanças de posição (transição CSS de 200 ms): mede depois que a animação para.
const caixa = async (page: Page, id: string) => {
  const el = page.getByTestId(`widget-${id}`);
  await expect.poll(() => el.evaluate((n) => n.getAnimations().length)).toBe(0);
  return (await el.boundingBox())!;
};

test('posiciona pela grade de 24 colunas, sem erro nem aviso do React', async ({ page }) => {
  const log = avisos(page);
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/grade/index.html');
  await expect(page.getByTestId('grade')).toHaveAttribute('data-breakpoint', 'lg');

  const w1 = await caixa(page, 'w1');
  const w2 = await caixa(page, 'w2');
  const w3 = await caixa(page, 'w3');
  // 6 colunas de 24; 6 linhas de 16 px com margem de 8: 6*16 + 5*8 = 136.
  expect(Math.round(w1.height)).toBe(136);
  expect(w2.x).toBeGreaterThan(w1.x + w1.width);
  expect(Math.abs(w3.width - 2 * w1.width - 8)).toBeLessThan(2);
  expect(log).toEqual([]);
});

test('arrasta um widget e informa o novo layout; botão dentro do cartão não arrasta', async ({ page }) => {
  const log = avisos(page);
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto('/grade/index.html');
  await expect(page.getByTestId('grade')).toHaveAttribute('data-breakpoint', 'lg');

  await page.getByTestId('widget-w1').getByRole('button').click();
  expect(await page.evaluate(() => window.__cliques)).toBe(1);

  const w1 = await caixa(page, 'w1');
  const w3 = await caixa(page, 'w3');
  await page.mouse.move(w1.x + 20, w1.y + 20);
  await page.mouse.down();
  await page.mouse.move(w1.x + 60, w1.y + 200, { steps: 10 });
  await page.mouse.move(w3.x + 40, w1.y + 300, { steps: 10 });
  await page.mouse.up();

  const ultimo = await page.evaluate(() => window.__layouts.at(-1) as { i: string; x: number; y: number }[]);
  const novo = ultimo.find((l) => l.i === 'w1')!;
  expect(novo.x).toBeGreaterThanOrEqual(12);
  expect(log).toEqual([]);
});

test('em tela de celular, empilha numa coluna na ordem de leitura', async ({ page }) => {
  const log = avisos(page);
  await page.setViewportSize({ width: 400, height: 900 });
  await page.goto('/grade/index.html');
  await expect(page.getByTestId('grade')).toHaveAttribute('data-breakpoint', 'xxs');

  const [a, b, c] = [await caixa(page, 'w1'), await caixa(page, 'w2'), await caixa(page, 'w3')];
  expect(Math.round(a.x)).toBe(Math.round(b.x));
  expect(Math.round(b.x)).toBe(Math.round(c.x));
  expect(b.y).toBeGreaterThan(a.y + a.height - 1);
  expect(c.y).toBeGreaterThan(b.y + b.height - 1);
  expect(log).toEqual([]);
});
