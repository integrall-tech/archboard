// Tarefa 6.3 (spec canvas-layout, "Desempenho com muitos widgets"): arrastar um widget num painel com 150
// widgets mantém o percentil 95 do tempo de quadro abaixo de 33 ms, no Chromium.
import { expect, test } from '@playwright/test';

/** Limite da spec: p95 do tempo de quadro durante o arrasto. */
const P95_MAXIMO_MS = 33;

test('arrasto com 150 widgets: p95 do tempo de quadro abaixo de 33 ms', async ({ page }) => {
  await page.setViewportSize({ width: 1600, height: 900 });
  await page.goto('/editor/index.html?painel=carga');
  await expect(page.locator('[data-canvas-item]')).toHaveCount(150);
  await expect(page.getByTestId('kpi-faturamento-0')).toContainText('R$');
  await page.waitForTimeout(1000);

  // Tempo entre quadros medido por requestAnimationFrame na página, só durante o arrasto.
  await page.evaluate(() => {
    const w = window as unknown as { quadros: number[]; medindo: boolean };
    w.quadros = [];
    w.medindo = true;
    let anterior = performance.now();
    const passo = (agora: number) => {
      w.quadros.push(agora - anterior);
      anterior = agora;
      if (w.medindo) requestAnimationFrame(passo);
    };
    requestAnimationFrame(passo);
  });

  const alvo = (await page.locator('[data-canvas-item="kpi-faturamento-0"]').boundingBox())!;
  const x = alvo.x + alvo.width / 2;
  const y = alvo.y + alvo.height / 2;
  await page.mouse.move(x, y);
  await page.mouse.down();
  // Ida e volta pela tela, um movimento por quadro, como a mão do autor.
  for (let i = 1; i <= 120; i++) {
    const t = i / 120;
    await page.mouse.move(x + Math.sin(t * Math.PI * 2) * 400, y + t * 300);
  }
  await page.mouse.up();

  const quadros = await page.evaluate(() => {
    const w = window as unknown as { quadros: number[]; medindo: boolean };
    w.medindo = false;
    return w.quadros.slice(1);
  });
  // O arrasto aconteceu: o widget terminou 300 px abaixo na janela (o caminho volta ao mesmo x).
  const depois = (await page.locator('[data-canvas-item="kpi-faturamento-0"]').boundingBox())!;
  expect(depois.y - alvo.y).toBeGreaterThan(250);
  const ordenados = [...quadros].sort((a, b) => a - b);
  const p95 = ordenados[Math.floor(ordenados.length * 0.95)]!;
  test.info().annotations.push({ type: 'p95', description: `${p95.toFixed(1)} ms em ${quadros.length} quadros` });
  console.log(`p95 do tempo de quadro: ${p95.toFixed(1)} ms (${quadros.length} quadros)`);
  expect(quadros.length).toBeGreaterThan(30);
  expect(p95).toBeLessThan(P95_MAXIMO_MS);
});
