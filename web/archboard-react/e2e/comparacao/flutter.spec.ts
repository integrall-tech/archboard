// add-flutter-renderer, tarefa 7.2: comparação web × Flutter das telas `viewer` e `display`. Este lado grava os
// valores visíveis de cada widget do web em valores-web.json (versionado); o teste do Flutter
// (flutter/archboard_flutter/test/comparacao/comparacao_test.dart) abre os mesmos painéis com os mesmos dados e
// compara. Aqui, o arquivo tem de bater com a tela: se a tela mudar, rode com ATUALIZAR_COMPARACAO=1 e faça commit.
import { readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { expect, test, type Page } from '@playwright/test';

const ARQUIVO = path.join(path.dirname(new URL(import.meta.url).pathname), 'valores-web.json');

/** Os painéis de cada tela, com os mesmos ids de widget dos JSON em e2e/fase1. */
const TELAS = {
  viewer: { url: '/fase1/index.html?tema=light', painel: '../fase1/painel.json' },
  display: { url: '/exibicao/index.html#t=demo', painel: '../fase1/telao.json' },
} as const;

const idsDe = (arquivo: string) =>
  (JSON.parse(readFileSync(path.join(path.dirname(ARQUIVO), arquivo), 'utf8')) as { widgets: { id: string }[] }).widgets.map((w) => w.id);

const linhas = (s: string) => s.split(/\n|\t/).map((x) => x.replace(/[  ]/g, ' ').replace(/\s+/g, ' ').trim()).filter(Boolean);

async function valores(page: Page, url: string, ids: string[]) {
  await page.clock.setFixedTime(new Date(2026, 10, 29, 10, 0, 0));
  await page.setViewportSize({ width: 1280, height: 900 });
  await page.goto(url);
  await expect(page.getByTestId('kpi-faturamento')).toContainText('R$');
  await page.waitForTimeout(500);
  const out: Record<string, string[]> = {};
  for (const id of ids) {
    const el = page.getByTestId(id).first();
    if ((await el.count()) === 0) continue;
    out[id] = linhas(await el.innerText());
  }
  return out;
}

test('valores visíveis do viewer e do display, para a comparação com o Flutter', async ({ page }) => {
  const atual: Record<string, Record<string, string[]>> = {};
  for (const [tela, { url, painel }] of Object.entries(TELAS)) atual[tela] = await valores(page, url, idsDe(painel));
  if (process.env.ATUALIZAR_COMPARACAO) writeFileSync(ARQUIVO, JSON.stringify(atual, null, 2) + '\n');
  expect(atual).toEqual(JSON.parse(readFileSync(ARQUIVO, 'utf8')));
});
