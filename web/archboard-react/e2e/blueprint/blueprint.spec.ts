// Spike da tarefa 3.1 do add-blueprint: @xyflow/react 13 + React 19 + Mantine 9, em StrictMode, no Chromium.
import { expect, test, type Page } from '@playwright/test';

const avisos = (page: Page) => {
  const lista: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') lista.push(m.text()); });
  page.on('pageerror', (e) => lista.push(e.message));
  return lista;
};

const abrir = async (page: Page) => {
  await page.setViewportSize({ width: 1280, height: 800 });
  await page.goto('/blueprint/index.html');
  await expect(page.getByTestId('node-n4')).toBeVisible();
};

/** Arrasta de uma porta de saída a uma de entrada, com passos, como o usuário. */
const ligar = async (page: Page, de: string, para: string) => {
  const a = (await page.getByTestId(`porta-${de}`).boundingBox())!;
  const b = (await page.getByTestId(`porta-${para}`).boundingBox())!;
  await page.mouse.move(a.x + a.width / 2, a.y + a.height / 2);
  await page.mouse.down();
  await page.mouse.move(b.x + b.width / 2, b.y + b.height / 2, { steps: 12 });
  await page.mouse.up();
};

test('desenha os nós com portas nomeadas, sem erro nem aviso do React', async ({ page }) => {
  const log = avisos(page);
  await abrir(page);
  await expect(page.getByTestId('contagem')).toHaveText('4 nós, 1 ligações');
  await expect(page.getByTestId('porta-n2-true')).toBeVisible();
  expect(log).toEqual([]);
});

test('liga portas, arrasta nó e exclui ligação pelo teclado', async ({ page }) => {
  const log = avisos(page);
  await abrir(page);
  await ligar(page, 'n2-true', 'n3-in');
  await expect(page.getByTestId('contagem')).toHaveText('4 nós, 2 ligações');
  expect(await page.evaluate(() => window.__ligacoes)).toEqual(['n2:true->n3:in']);

  const antes = (await page.getByTestId('node-n4').boundingBox())!;
  await page.mouse.move(antes.x + 100, antes.y + 30);
  await page.mouse.down();
  await page.mouse.move(antes.x + 200, antes.y + 80, { steps: 50 });
  await page.mouse.up();
  // O arrasto começa no primeiro passo do mouse que passa o limiar (1 px): esse passo (2 px aqui) não conta.
  const depois = (await page.getByTestId('node-n4').boundingBox())!;
  expect(depois.x - antes.x).toBeGreaterThanOrEqual(97);
  expect(depois.x - antes.x).toBeLessThanOrEqual(100);
  const pos = (await page.evaluate(() => window.__posicoes.n4))!;
  expect(pos.x).toBeCloseTo(420, -1);
  expect(pos.y).toBeCloseTo(310, -1);

  // Seleciona o nó e o exclui: as ligações dele saem junto.
  await page.getByTestId('node-n2').click();
  await page.keyboard.press('Delete');
  await expect(page.getByTestId('contagem')).toHaveText('3 nós, 0 ligações');
  expect(log).toEqual([]);
});

test('recusa a ligação que fecha ciclo sem timer e aceita pelo timer', async ({ page }) => {
  await abrir(page);
  await ligar(page, 'n2-true', 'n3-in');
  await ligar(page, 'n3-out', 'n1-recarregar');
  await expect(page.getByTestId('contagem')).toHaveText('4 nós, 2 ligações');
  expect(await page.evaluate(() => window.__recusadas)).toContain('n3->n1');
  await ligar(page, 'n3-out', 'n4-start');
  await ligar(page, 'n4-tick', 'n1-recarregar');
  await expect(page.getByTestId('contagem')).toHaveText('4 nós, 4 ligações');
});

test('aproxima com a roda e com os controles', async ({ page }) => {
  await abrir(page);
  const antes = (await page.getByTestId('node-n1').boundingBox())!;
  await page.getByRole('button', { name: /zoom in/i }).click();
  await expect.poll(async () => (await page.getByTestId('node-n1').boundingBox())!.width).toBeGreaterThan(antes.width * 1.1);
  const c = (await page.getByTestId('blueprint-canvas').boundingBox())!;
  await page.mouse.move(c.x + 500, c.y + 250);
  await page.mouse.wheel(0, 600);
  await expect.poll(async () => (await page.getByTestId('node-n1').boundingBox())!.width).toBeLessThan(antes.width);
});
