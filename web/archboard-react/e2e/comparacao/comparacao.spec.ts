// Tarefas 8.1 e 8.2 (spec designer, "Fidelidade ao contrato de tela" e "Comparação com o protótipo"): cada
// tela do contrato é aberta no protótipo (prototype/index.html) e na implementação, com os dados falsos do
// protótipo, e as duas precisam ter as regiões `data-testid` do contrato e os mesmos valores visíveis.
// Cores e fontes não entram. As regiões vêm de docs/prototipo/contrato-de-telas.md, que é a fonte.
import { readFileSync } from 'node:fs';
import path from 'node:path';
import { expect, test, type Locator, type Page } from '@playwright/test';

const RAIZ = path.resolve(process.cwd(), '../..');
const PROTOTIPO = 'file://' + path.join(RAIZ, 'prototype/index.html');

/** Telas do contrato, com rota no protótipo, pacote e regiões obrigatórias. */
function contrato() {
  const md = readFileSync(path.join(RAIZ, 'docs/prototipo/contrato-de-telas.md'), 'utf8');
  const linhas = md.split('\n').filter((l) => /^\| `[a-z-]+` \| `#/.test(l));
  return linhas.map((l) => {
    const [, tela, rota, pacote, regioes] = l.split('|').map((c) => c.trim());
    return { tela: tela!.replace(/`/g, ''), rota: rota!.replace(/`/g, ''), pacote: pacote!, regioes: [...regioes!.matchAll(/`([^`]+)`/g)].map((m) => m[1]!) };
  });
}

/** Telas já construídas: onde abrir a implementação e como revelar regiões que só aparecem com uma ação. */
interface Tela {
  url: string;
  pronto: (p: Page) => Promise<void>;
  /** Região que só aparece depois de uma ação: a mesma ação nas duas telas. */
  revelar?: Record<string, (p: Page, prototipo: boolean) => Promise<void>>;
  /** Valores visíveis comparados (no protótipo, dentro da seção da tela). */
  valores: (raiz: Locator, prototipo: boolean) => Promise<Record<string, string[]>>;
}

const linhasDe = async (l: Locator) => (await l.innerText()).split(/\n|\t/).map((s) => s.replace(/\s+/g, ' ').trim()).filter(Boolean);

/** Conteúdo dos widgets do painel da fase 1: os ids internos são os mesmos no protótipo e no pacote. */
const WIDGETS = ['kpi-faturamento', 'kpi-pedidos', 'kpi-ticket', 'kpi-positivacao', 'chart-por-dia', 'chart-por-familia',
  'ranking-vendedores', 'metas-supervisor', 'gauge-meta'];

/**
 * Diferenças conhecidas, com o motivo. O protótipo desenha a linha em SVG sem eixos, com três anotações; o
 * gráfico do pacote (ECharts, ADR-020) mostra os eixos com os mesmos dias e valores, e o pico fica na dica.
 */
const ANOTACOES_DO_PROTOTIPO: Record<string, string[]> = {
  'chart-por-dia': ['dia 15', 'pico R$ 61 mil', 'dia 28'],
  // O link de exibição é destino do telão (canvas livre), que chega no add-free-canvas.
  destinos: ['Link de exibição'],
};

const valoresDosWidgets = async (raiz: Locator, prototipo: boolean) => {
  const out: Record<string, string[]> = {};
  for (const id of WIDGETS) {
    const r = raiz.getByTestId(id).first();
    // Nem toda tela tem os nove widgets (o telão tem seis): compara-se o que o protótipo mostra. Um widget do
    // protótipo que falte na implementação aparece como valores ausentes na comparação.
    if (prototipo ? !(await r.isVisible()) : (await r.count()) === 0) continue;
    await expect(r, id).toBeVisible();
    out[id] = (await linhasDe(r)).flatMap((s) => s.split(/ (?=\d+%$)/));
  }
  return out;
};

const TELAS: Record<string, Tela> = {
  viewer: {
    url: '/fase1/index.html',
    pronto: async (p) => { await expect(p.getByTestId('kpi-faturamento')).toContainText('R$'); await p.waitForTimeout(500); },
    valores: valoresDosWidgets,
  },
  'designer-grid': {
    url: '/editor/index.html',
    pronto: async (p) => { await expect(p.getByTestId('kpi-faturamento')).toContainText('R$'); await p.waitForTimeout(500); },
    revelar: {
      layers: async (p) => { await p.getByRole('tab', { name: 'Camadas' }).first().click(); },
    },
    valores: async (raiz, prototipo) => ({
      ...(await valoresDosWidgets(raiz, prototipo)),
      // Nome do painel e camadas: o título de cada widget.
      nome: [(await raiz.getByTestId('dashboard-name').innerText()).trim()],
      camadas: prototipo
        ? await raiz.locator('[data-testid="layers"] li > span').allInnerTexts()
        : await raiz.locator('[data-testid="layers"] [data-layer] button[aria-pressed] > :first-child').allInnerTexts(),
    }),
  },
  // add-free-canvas: o telão do protótipo (mesmas posições em pixels) no editor e na exibição pelo link.
  'designer-canvas': {
    url: '/editor/index.html?painel=telao',
    pronto: async (p) => { await expect(p.getByTestId('kpi-faturamento')).toContainText('R$'); await p.waitForTimeout(500); },
    revelar: {
      'canvas-layers': async (p, prototipo) => { if (!prototipo) await p.getByRole('tab', { name: 'Camadas' }).first().click(); },
      // O protótipo abre com o medidor selecionado; na implementação, clica-se nele.
      'prop-x': async (p, prototipo) => { if (!prototipo) await p.locator('[data-canvas-item="gauge-meta"]').click(); },
      'prop-y': async (p, prototipo) => { if (!prototipo) await p.locator('[data-canvas-item="gauge-meta"]').click(); },
    },
    valores: async (raiz, prototipo) => {
      const widgets = await valoresDosWidgets(raiz, prototipo);
      // Posição do widget selecionado (o medidor), em pixels da tela. Na implementação, o Esc da conferência
      // das regiões tirou a seleção: seleciona-se de novo.
      if (prototipo) {
        return { ...widgets, posicao: [await raiz.getByTestId('prop-x').innerText(), await raiz.getByTestId('prop-y').innerText()].map((s) => s.trim()) };
      }
      await raiz.locator('[data-canvas-item="gauge-meta"]').click();
      return { ...widgets, posicao: [await raiz.getByTestId('prop-x').inputValue(), await raiz.getByTestId('prop-y').inputValue()] };
    },
  },
  // add-blueprint: o grafo do protótipo (seis nós, quatro ligações) no editor do blueprint.
  blueprint: {
    url: '/editor/index.html?painel=blueprint',
    pronto: async (p) => {
      await expect(p.getByTestId('kpi-faturamento')).toContainText('R$');
      await p.getByTestId('open-blueprint').click();
      await expect(p.getByTestId('node-n6')).toBeVisible();
    },
    valores: async (raiz, prototipo) => ({
      nos: (await raiz.locator('[data-testid^="node-"]').evaluateAll((els) => els.map((e) => e.getAttribute('data-testid')))).sort() as string[],
      contagem: prototipo
        ? [(await raiz.locator('.vlist li').filter({ hasText: 'nós' }).innerText()).trim()]
        : [(await raiz.getByTestId('blueprint-count').innerText()).trim()],
    }),
  },
  display: {
    url: '/exibicao/index.html#t=demo',
    pronto: async (p) => { await expect(p.getByTestId('kpi-faturamento')).toContainText('R$'); await p.waitForTimeout(500); },
    valores: valoresDosWidgets,
  },
  'dashboards-list': {
    url: '/telas/index.html?tela=paineis',
    pronto: async (p) => { await expect(p.getByTestId('dashboards-table').locator('tbody tr').first()).toBeVisible(); },
    revelar: { 'new-dialog': async (p) => { await p.getByTestId('new-dashboard').click(); } },
    valores: async (raiz) => {
      const linhas = raiz.getByTestId('dashboards-table').locator('tbody tr');
      const col = async (i: number) => (await linhas.locator(`td:nth-child(${i})`).allInnerTexts()).map((s) => s.trim());
      // Destino: as partes em qualquer ordem (o protótipo mostra papel · slot; a tela, slot · papel · usuário).
      const destinos = (await col(4)).map((s) => s.split(' · ').filter((x) => x !== 'qualquer').sort().join(' · '));
      return { nomes: await col(1), modos: await col(2), estados: await col(3), destinos, autores: await col(6) };
    },
  },
  datasets: {
    url: '/telas/index.html?tela=datasets',
    pronto: async (p) => { await expect(p.getByTestId('datasets-table').locator('tbody tr').first()).toBeVisible(); },
    // As conexões ficam numa aba na implementação (add-http-and-stream-datasets).
    revelar: { 'connections-table': async (p, prototipo) => { if (!prototipo) await p.getByRole('tab', { name: 'Conexões' }).click(); } },
    valores: async (raiz, prototipo) => {
      const linhas = raiz.getByTestId('datasets-table').locator('tbody tr');
      const valores: Record<string, string[]> = {
        chaves: (await linhas.locator('td:nth-child(1)').allInnerTexts()).map((s) => s.trim()).sort(),
        tipos: (await linhas.locator('td:nth-child(2)').allInnerTexts()).map((s) => s.trim().split(/\s/)[0]!).sort(),
      };
      // Conexões: chave, tipo e endereço (colunas 1 a 3 nas duas telas).
      if (!prototipo) await raiz.page().getByRole('tab', { name: 'Conexões' }).click();
      const cx = raiz.getByTestId('connections-table').locator('tbody tr');
      for (const [i, nome] of [[1, 'conexoes'], [2, 'tiposDeConexao'], [3, 'enderecos']] as const) {
        valores[nome] = (await cx.locator(`td:nth-child(${i})`).allInnerTexts()).map((s) => s.trim()).sort();
      }
      return valores;
    },
  },
  'tenant-settings': {
    url: '/telas/index.html?tela=parametros',
    pronto: async (p) => { await expect(p.locator('[data-testid^="setting-"]').first()).toBeVisible(); },
    valores: async (raiz) => {
      const itens = raiz.locator('[data-testid^="setting-"]');
      const chaves = (await itens.evaluateAll((ns) => ns.map((n) => n.getAttribute('data-testid')!))).sort();
      // Valor dos campos numéricos (os de opção e de liga/desliga mudam de controle entre as duas telas).
      const numeros: string[] = [];
      for (const c of chaves) {
        // O NumberInput do Mantine é um campo de texto: vale o primeiro campo cujo valor é só número.
        const campos = raiz.getByTestId(c).locator('input:not([type="checkbox"]):not([type="hidden"]):not([type="radio"])');
        for (const v of await campos.evaluateAll((ns) => ns.map((n) => (n as HTMLInputElement).value))) {
          if (/^[\d.]+$/.test(v)) { numeros.push(`${c}=${v.replace(/\D/g, '')}`); break; }
        }
      }
      return { chaves, numeros };
    },
  },
};

/** A região aparece (depois da ação que a revela, se houver)? Diálogos abrem com animação: espera um pouco. */
async function visivel(page: Page, r: string, revelar?: (p: Page) => Promise<void>): Promise<boolean> {
  const alvo = page.getByTestId(r).first();
  if (revelar && !(await alvo.isVisible())) await revelar(page);
  return alvo.waitFor({ state: 'visible', timeout: 3000 }).then(() => true, () => false);
}

const ROTA_PARA_SECAO: Record<string, string> = {
  '#paineis': '#s-paineis', '#designer': '#s-designer', '#canvas': '#s-canvas', '#blueprint': '#s-blueprint', '#telao': '#s-telao', '#dados': '#s-dados', '#visualizador': '#s-visualizador', '#parametros': '#s-parametros',
};

for (const { tela, rota, pacote, regioes } of contrato()) {
  const construida = TELAS[tela];
  test(`${tela} (${pacote}): regiões do contrato e valores iguais ao protótipo`, async ({ page }) => {
    test.skip(!construida, `tela de outro pacote (${pacote}), ainda não construída`);
    const t = construida!;
    await page.setViewportSize({ width: 1440, height: 900 });

    // Protótipo.
    await page.goto(PROTOTIPO + rota);
    const secao = page.locator(ROTA_PARA_SECAO[rota]!);
    await expect(secao).toBeVisible();
    const noPrototipo: Record<string, boolean> = {};
    for (const r of regioes) {
      if (r.includes('{')) { noPrototipo[r] = (await secao.locator(`[data-testid^="${r.split('{')[0]}"]`).count()) > 0; continue; }
      noPrototipo[r] = await visivel(page, r, t.revelar?.[r] && ((p) => t.revelar![r]!(p, true)));
      await page.keyboard.press('Escape');
    }
    const valoresProtótipo = await t.valores(secao, true);
    for (const [id, anot] of Object.entries(ANOTACOES_DO_PROTOTIPO)) {
      if (!valoresProtótipo[id]) continue;
      valoresProtótipo[id] = valoresProtótipo[id]!.filter((v) => !anot.includes(v));
      // Só anotações (a linha do protótipo não tem rótulos de dados): a região é conferida, os valores não.
      if (valoresProtótipo[id]!.length === 0) delete valoresProtótipo[id];
    }

    // Implementação.
    await page.goto(t.url);
    await t.pronto(page);
    const naImplementacao: Record<string, boolean> = {};
    for (const r of regioes) {
      if (r.includes('{')) { naImplementacao[r] = (await page.locator(`[data-testid^="${r.split('{')[0]}"]`).count()) > 0; continue; }
      naImplementacao[r] = await visivel(page, r, t.revelar?.[r] && ((p) => t.revelar![r]!(p, false)));
      if (r !== 'layers' && r !== 'canvas-layers' && r !== 'connections-table') await page.keyboard.press('Escape');
    }
    const valoresImplementacao = await t.valores(page.locator('body'), false);

    // Regiões: todas as do contrato nas duas telas.
    const todas = Object.fromEntries(regioes.map((r) => [r, true]));
    expect(noPrototipo, 'protótipo').toEqual(todas);
    expect(naImplementacao, 'implementação').toEqual(todas);
    // Valores: cada valor visível do protótipo aparece na implementação.
    for (const [chave, lista] of Object.entries(valoresProtótipo)) {
      // Lista vazia faria a comparação passar sem conferir nada.
      expect(lista.length, `${tela} · ${chave}: nenhum valor lido no protótipo`).toBeGreaterThan(0);
      const construidos = valoresImplementacao[chave] ?? [];
      const faltando = lista.filter((v) => !construidos.includes(v));
      expect(faltando, `${tela} · ${chave}: valores do protótipo ausentes na implementação`).toEqual([]);
    }
  });
}
