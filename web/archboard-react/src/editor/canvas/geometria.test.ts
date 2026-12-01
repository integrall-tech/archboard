// Tarefa 6.1: testes do motor de canvas (encaixe, alinhamento, rotação, grupos, camadas).
import { describe, expect, it } from 'vitest';
import {
  agrupar, ALCAS, alinhar, desagrupar, distribuir, encaixar, envolvente, girar, intersecta, normalizarAngulo, redimensionar,
  reordenar, type Caixa,
} from './geometria';

const tela = { w: 1920, h: 1080 };

describe('encaixe e guias', () => {
  // Cenário: Alinhamento ao arrastar — a 4 px da borda esquerda de outro, encaixa e mostra guia vertical.
  it('borda esquerda a 4 px encaixa na mesma coordenada, com guia vertical', () => {
    const outro = { x: 200, y: 100, w: 300, h: 200 };
    const r = encaixar({ x: 204, y: 500, w: 300, h: 200 }, [outro], tela, 8);
    expect(r.dx).toBe(-4);
    expect(r.guias.some((g) => g.eixo === 'x' && g.pos === 200 && g.tipo === 'borda')).toBe(true);
  });

  it('centro com centro e centro da tela', () => {
    const r = encaixar({ x: 857, y: 300, w: 200, h: 100 }, [], tela, 8);
    // Centro em 957; o da tela em 960.
    expect(r.dx).toBe(3);
    expect(r.guias.find((g) => g.eixo === 'x')!.tipo).toBe('centro');
  });

  it('fora da distância, nada encaixa', () => {
    const r = encaixar({ x: 330, y: 333, w: 100, h: 100 }, [{ x: 200, y: 200, w: 100, h: 50 }], tela, 8);
    expect([r.dx, r.dy, r.guias]).toEqual([0, 0, []]);
  });

  it('espaçamento igual ao vão que já existe entre vizinhos', () => {
    // A e B com 40 px de vão; o que move fica a 43 px de B: encaixa a 40.
    const a = { x: 100, y: 100, w: 100, h: 100 };
    const b = { x: 240, y: 100, w: 100, h: 100 };
    const r = encaixar({ x: 383, y: 100, w: 100, h: 100 }, [a, b], { w: 5000, h: 5000 }, 8);
    expect(r.dx).toBe(-3);
    expect(r.guias.some((g) => g.tipo === 'espaco')).toBe(true);
  });
});

describe('redimensionar e girar', () => {
  it('canto inferior direito cresce; o canto oposto fica', () => {
    expect(redimensionar({ x: 100, y: 100, w: 200, h: 100 }, ALCAS.se!, 50, 20)).toMatchObject({ x: 100, y: 100, w: 250, h: 120 });
  });

  it('alça esquerda move o x e encolhe; mínimo respeitado', () => {
    expect(redimensionar({ x: 100, y: 100, w: 200, h: 100 }, ALCAS.w!, 30, 0)).toMatchObject({ x: 130, w: 170, h: 100 });
    expect(redimensionar({ x: 100, y: 100, w: 200, h: 100 }, ALCAS.w!, 500, 0, { minW: 40 })).toMatchObject({ x: 260, w: 40 });
  });

  it('Shift no canto mantém a proporção', () => {
    const c = redimensionar({ x: 0, y: 0, w: 200, h: 100 }, ALCAS.se!, 100, 10, { proporcional: true });
    expect(c.w / c.h).toBeCloseTo(2, 1);
    expect(c.w).toBe(300);
  });

  it('em widget girado 90°, puxar para baixo na tela alonga a largura e o canto oposto fica', () => {
    const c = { x: 100, y: 100, w: 200, h: 100, rotation: 90 };
    const n = redimensionar(c, ALCAS.e!, 0, 50);
    expect(n.w).toBe(250);
    expect(n.h).toBe(100);
    // Borda oposta (o "w" local, que girado é o topo na tela) continua em y = 150 - 100 = 50.
    const topoAntes = envolvente(c).y;
    expect(envolvente(n).y).toBe(topoAntes);
  });

  it('girar pelo ponteiro, com passos de 15° com Shift', () => {
    const c = { x: 0, y: 0, w: 100, h: 100 };
    // Ponteiro à direita do centro: 90°.
    expect(girar(c, 200, 50)).toBe(90);
    expect(girar(c, 200, 58, true)).toBe(90);
    expect(girar(c, 200, 80, true)).toBe(105);
    expect(normalizarAngulo(270)).toBe(-90);
  });

  it('retângulo envolvente de um widget girado', () => {
    const e = envolvente({ x: 0, y: 0, w: 200, h: 100, rotation: 90 });
    expect([Math.round(e.x), Math.round(e.y), Math.round(e.w), Math.round(e.h)]).toEqual([50, -50, 100, 200]);
    expect(intersecta({ x: 0, y: 0, w: 10, h: 10 }, { x: 9, y: 9, w: 5, h: 5 })).toBe(true);
    expect(intersecta({ x: 0, y: 0, w: 10, h: 10 }, { x: 10, y: 0, w: 5, h: 5 })).toBe(false);
  });
});

describe('alinhar e distribuir', () => {
  const sel = new Map<string, Caixa>([['a', { x: 100, y: 10, w: 100, h: 50 }], ['b', { x: 300, y: 80, w: 50, h: 50 }], ['c', { x: 220, y: 200, w: 80, h: 40 }]]);

  it('à esquerda e ao centro vertical pela seleção', () => {
    expect([...alinhar(sel, 'left', tela).values()].map((c) => c.x)).toEqual([100, 100, 100]);
    const centro = alinhar(sel, 'vcenter', tela);
    expect([...centro.values()].map((c) => c.y + c.h / 2)).toEqual([125, 125, 125]);
  });

  it('um só alinha pela tela', () => {
    expect(alinhar(new Map([['a', { x: 10, y: 10, w: 100, h: 50 }]]), 'right', tela).get('a')!.x).toBe(1820);
  });

  it('distribui com vãos iguais; precisa de 3', () => {
    const d = distribuir(sel, 'h');
    const ordenados = [...d.values()].sort((p, q) => p.x - q.x);
    const vaos = ordenados.slice(1).map((c, i) => c.x - (ordenados[i]!.x + ordenados[i]!.w));
    expect(vaos[0]).toBeCloseTo(vaos[1]!, 0);
    expect(d.get('a')!.x).toBe(100);
    expect(d.get('b')!.x).toBe(300);
    expect(distribuir(new Map([...sel].slice(0, 2)), 'h')).toEqual(new Map([...sel].slice(0, 2)));
  });
});

describe('grupos (ADR-022, item 7)', () => {
  // Cenário: Agrupar e desagrupar — voltam à mesma posição absoluta.
  it('agrupar dá posições relativas; desagrupar devolve as absolutas', () => {
    const sel = new Map<string, Caixa>([['a', { x: 100, y: 200, w: 300, h: 100, rotation: 0 }], ['b', { x: 500, y: 250, w: 200, h: 200, rotation: 0 }]]);
    const { grupo, filhos } = agrupar(sel);
    expect(grupo).toEqual({ x: 100, y: 200, w: 600, h: 250, rotation: 0 });
    expect(filhos.get('b')).toMatchObject({ x: 400, y: 50 });
    expect(desagrupar(grupo, filhos)).toEqual(sel);
  });

  it('desagrupar um grupo girado incorpora a rotação', () => {
    const grupo = { x: 0, y: 0, w: 200, h: 100, rotation: 90 };
    const filhos = new Map<string, Caixa>([['a', { x: 0, y: 0, w: 100, h: 100, rotation: 0 }]]);
    const a = desagrupar(grupo, filhos).get('a')!;
    // Centro do filho (50, 50) a -50 do centro do grupo em x; girado 90°, fica acima: (100, 0).
    expect([a.x + a.w / 2, a.y + a.h / 2, a.rotation]).toEqual([100, 0, 90]);
  });
});

describe('ordem de empilhamento', () => {
  const irmaos = [{ id: 'a', z: 1 }, { id: 'b', z: 2 }, { id: 'c', z: 3 }, { id: 'd', z: 4 }];
  const ordem = (m: Map<string, number>) => [...m].sort((x, y) => x[1] - y[1]).map(([id]) => id).join('');

  it('para frente, para trás, topo e fundo', () => {
    expect(ordem(reordenar(irmaos, new Set(['b']), 'frente'))).toBe('acbd');
    expect(ordem(reordenar(irmaos, new Set(['c']), 'tras'))).toBe('acbd');
    expect(ordem(reordenar(irmaos, new Set(['a', 'c']), 'topo'))).toBe('bdac');
    expect(ordem(reordenar(irmaos, new Set(['d']), 'fundo'))).toBe('dabc');
    // Já no topo, não muda.
    expect(ordem(reordenar(irmaos, new Set(['d']), 'frente'))).toBe('abcd');
  });
});
