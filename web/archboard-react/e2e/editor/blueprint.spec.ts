// Editor do blueprint (add-blueprint, 3.2 e 3.3) no Chromium: tela "blueprint" do contrato, nós da paleta e da
// lista de widgets, ligação entre portas, ciclo sem timer recusado, arrasto e exclusão, tudo gravado no rascunho.
// Tarefa 5.3: o grafo rodando na pré-visualização, com popup de outro painel, variável, visibilidade e console.
import { expect, test, type Page } from '@playwright/test';

type Doc = { blueprint?: { nodes: { id: string; kind: string; x: number; y: number }[]; edges: { from: string; to: string }[] } };

const avisos = (page: Page) => {
  const lista: string[] = [];
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') lista.push(m.text()); });
  page.on('pageerror', (e) => lista.push(e.message));
  return lista;
};

const gravado = (page: Page) => page.evaluate(() => (window as unknown as { documento?: Doc }).documento?.blueprint);

/** Arrasta da porta de saída à de entrada, com passos, como o usuário. */
async function ligar(page: Page, de: string, para: string) {
  const a = (await page.getByTestId(`port-${de}`).boundingBox())!;
  const b = (await page.getByTestId(`port-${para}`).boundingBox())!;
  await page.mouse.move(a.x + a.width / 2, a.y + a.height / 2);
  await page.mouse.down();
  await page.mouse.move(b.x + b.width / 2, b.y + b.height / 2, { steps: 15 });
  await page.mouse.up();
}

async function abrir(page: Page) {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html');
  await page.getByTestId('open-blueprint').click();
  await expect(page.locator('[data-screen="blueprint"]')).toBeVisible();
}

test('monta o grafo pela paleta e grava no rascunho, sem erro nem aviso', async ({ page }) => {
  const log = avisos(page);
  await abrir(page);
  const canvas = page.getByTestId('blueprint-canvas');
  await page.getByTestId('palette-condition').dragTo(canvas, { targetPosition: { x: 120, y: 120 } });
  await page.getByTestId('palette-transform').dragTo(canvas, { targetPosition: { x: 520, y: 120 } });
  await page.getByTestId('palette-timer').dragTo(canvas, { targetPosition: { x: 320, y: 380 } });
  await expect(page.getByTestId('node-n3')).toBeVisible();

  await ligar(page, 'n1-true', 'n2-in');
  await expect.poll(async () => (await gravado(page))?.edges).toEqual([{ from: 'n1:true', to: 'n2:in' }]);

  // De volta à entrada da condição sem passar pelo temporizador: recusada, com o motivo.
  await ligar(page, 'n2-out', 'n1-in');
  await expect(page.getByTestId('blueprint-props').getByRole('alert')).toContainText('ciclo sem temporizador');
  // Pelo temporizador, o ciclo vale.
  await ligar(page, 'n2-out', 'n3-start');
  await ligar(page, 'n3-tick', 'n1-in');
  await expect.poll(async () => (await gravado(page))?.edges.length).toBe(3);
  expect(log).toEqual([]);
});

test('arrasta nó, exclui pelo teclado e desfaz', async ({ page }) => {
  await abrir(page);
  const canvas = page.getByTestId('blueprint-canvas');
  await page.getByTestId('palette-condition').dragTo(canvas, { targetPosition: { x: 120, y: 120 } });
  await page.getByTestId('palette-transform').dragTo(canvas, { targetPosition: { x: 520, y: 120 } });
  await ligar(page, 'n1-true', 'n2-in');
  await expect.poll(async () => (await gravado(page))?.edges.length).toBe(1);

  const antes = (await gravado(page))!.nodes.find((n) => n.id === 'n2')!;
  const caixa = (await page.getByTestId('node-n2').boundingBox())!;
  await page.mouse.move(caixa.x + 60, caixa.y + 15);
  await page.mouse.down();
  await page.mouse.move(caixa.x + 60, caixa.y + 215, { steps: 40 });
  await page.mouse.up();
  await expect.poll(async () => (await gravado(page))!.nodes.find((n) => n.id === 'n2')!.y - antes.y).toBeGreaterThan(150);

  await page.getByTestId('node-n1').click();
  await expect(page.getByTestId('blueprint-props')).toContainText('n1');
  await page.keyboard.press('Delete');
  await expect(page.getByTestId('node-n1')).toHaveCount(0);
  await expect.poll(async () => gravado(page)).toMatchObject({ nodes: [{ id: 'n2' }], edges: [] });

  await page.getByTestId('undo').click();
  await expect(page.getByTestId('node-n1')).toBeVisible();
  await expect.poll(async () => (await gravado(page))?.edges.length).toBe(1);
});

test('nó de widget traz as portas da definição', async ({ page }) => {
  await abrir(page);
  const primeiro = page.getByTestId('blueprint-palette').locator('[data-testid^="palette-widget-"]').first();
  await primeiro.click();
  await expect(page.getByTestId('node-n1')).toHaveAttribute('data-kind', 'widget');
  await expect(page.getByTestId('node-n1').locator('[data-testid^="port-n1-"]').first()).toBeVisible();
});

test('tela do blueprint sem violações WCAG 2.2 AA (axe-core)', async ({ page }) => {
  const { default: AxeBuilder } = await import('@axe-core/playwright');
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html?painel=blueprint');
  await page.getByTestId('open-blueprint').click();
  await expect(page.getByTestId('node-n6')).toBeVisible();
  // O mouse fica sobre o botão: o tooltip dele, no meio da animação de entrada, ainda é translúcido.
  await page.mouse.move(700, 880);
  await expect(page.getByRole('tooltip')).toHaveCount(0);
  const tags = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'];
  const r = await new AxeBuilder({ page }).withTags(tags).analyze();
  expect(r.violations.map((v) => `${v.id}: ${v.nodes.map((n) => `${n.target.join(' ')} ${n.html.slice(0, 160)} ${n.failureSummary ?? ''}`).join(', ')}`)).toEqual([]);
  await page.getByTestId('node-n2').click();
  await expect(page.getByTestId('blueprint-props')).toContainText('n2');
  const r2 = await new AxeBuilder({ page }).withTags(tags).analyze();
  expect(r2.violations.map((v) => `${v.id}: ${v.nodes.map((n) => `${n.target.join(' ')} ${n.html.slice(0, 160)} ${n.failureSummary ?? ''}`).join(', ')}`)).toEqual([]);
});

// Cenário: Tentativa de acesso ao navegador (spec blueprint, "Expressões restritas").
test('expressão que tenta o navegador fica marcada e não é gravada', async ({ page }) => {
  await abrir(page);
  await page.getByTestId('palette-condition').click();
  const campo = page.getByTestId('prop-expr');
  await campo.fill('window.location');
  await expect(campo).toHaveAttribute('aria-invalid', 'true');
  await expect(page.getByTestId('node-props')).toContainText('nome desconhecido');
  await campo.blur();
  await page.waitForTimeout(500);
  expect((await gravado(page))?.nodes[0]).toMatchObject({ kind: 'condition', expr: 'valor' });
  await campo.fill('contem(maiusculas(valor.nome), "SUL")');
  await campo.press('Enter');
  await expect.poll(async () => (await gravado(page))?.nodes[0]).toMatchObject({ expr: 'contem(maiusculas(valor.nome), "SUL")' });
});

// Tarefa 5.3, cenários "Clique abre detalhamento" e "Ocultar sem reorganizar", no Chromium.
test('na pré-visualização, o grafo abre o popup, grava a variável, oculta sem mover a grade e mostra o console', async ({ page }) => {
  const lista = avisos(page);
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html?painel=blueprint-execucao');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.getByRole('button', { name: 'Pré-visualizar' }).click();
  const previa = page.getByTestId('editor-preview');
  const ranking = previa.getByTestId('ranking-vendedores');
  await expect(ranking.getByRole('row').first()).toBeVisible();
  const consoleDoBlueprint = page.getByTestId('blueprint-console');
  await expect(consoleDoBlueprint).toBeVisible();

  // "Ana Prado": a condição vai por true e abre o outro painel, por slot, num diálogo sobre o painel.
  await ranking.getByRole('row', { name: /Ana Prado/ }).click();
  const dialogo = page.getByRole('dialog');
  await expect(dialogo).toBeVisible();
  await expect(dialogo.getByTestId('kpi-pedidos')).toBeVisible();
  await expect(consoleDoBlueprint.getByRole('listitem').first()).toContainText('n2 · in');
  await expect(consoleDoBlueprint).toContainText('n3 · open');
  await page.keyboard.press('Escape');
  await expect(dialogo).toBeHidden();

  // Outro vendedor: por false, grava a variável e alterna o medidor, que some sem mover os vizinhos.
  const caixa = (id: string) => previa.locator(`[data-cell="${id}"]`).boundingBox();
  const antes = await caixa('metas-supervisor');
  await ranking.getByRole('row').nth(1).click();
  await expect(previa.locator('[data-cell="gauge-meta"]')).toHaveAttribute('data-hidden', 'true');
  await expect(previa.getByTestId('gauge-meta')).toBeHidden();
  expect(await caixa('metas-supervisor')).toEqual(antes);
  await expect(consoleDoBlueprint).toContainText('n4 · set');
  await expect(consoleDoBlueprint).toContainText('n5 · toggle');
  expect(lista).toEqual([]);
});

// Portas e rótulos ficam abaixo do cabeçalho do nó (tipo, título e configuração), sem sobrepor o texto. A folga
// de 3 px é a borda do nó (2 px quando selecionado); a sobreposição que este teste pegou era de uns 16 px.
test('portas não sobrepõem o cabeçalho do nó', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html?painel=blueprint');
  await page.getByTestId('open-blueprint').click();
  await expect(page.getByTestId('node-n6')).toBeVisible();
  const invasoes = await page.locator('[data-testid^="node-"]').evaluateAll((nos) => nos.flatMap((no) => {
    const cabecalho = no.firstElementChild!.getBoundingClientRect();
    const portas = [...no.querySelectorAll('[data-testid^="port-"]')];
    const rotulos = portas.map((p) => p.nextElementSibling).filter((e): e is Element => !!e);
    return [...portas, ...rotulos].filter((e) => e.getBoundingClientRect().top < cabecalho.bottom - 3)
      .map((e) => `${no.getAttribute('data-testid')}: ${e.getAttribute('data-testid') ?? e.textContent}`);
  }));
  expect(invasoes).toEqual([]);
});

// O grafo do protótipo roda com o evento real do ranking ({ field, value }): o primeiro clique escolhe o
// vendedor; clicar de novo no vendedor escolhido abre o detalhe.
test('grafo do protótipo: primeiro clique escolhe o vendedor, o segundo abre o detalhe', async ({ page }) => {
  const lista = avisos(page);
  await page.setViewportSize({ width: 1440, height: 900 });
  await page.goto('/editor/index.html?painel=blueprint');
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.getByRole('button', { name: 'Pré-visualizar' }).click();
  const ranking = page.getByTestId('editor-preview').getByTestId('ranking-vendedores');
  const ana = ranking.getByRole('row', { name: /Ana Prado/ });
  await ana.click();
  const consoleDoBlueprint = page.getByTestId('blueprint-console');
  await expect(consoleDoBlueprint).toContainText('n4 · set ← {"field":"vendedor","value":"Ana Prado"}');
  await expect(page.getByRole('dialog')).toHaveCount(0);
  await ana.click();
  await expect(page.getByRole('dialog')).toBeVisible();
  await expect(consoleDoBlueprint).toContainText('n3 · open');
  expect(lista).toEqual([]);
});
