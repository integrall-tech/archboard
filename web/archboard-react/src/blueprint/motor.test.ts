import { describe, expect, it } from 'vitest';
import type { Dashboard } from '../modelo';
import type { Valor } from './expressoes';
import { BlueprintMotor, type MotorEffects, type MotorLog } from './motor';
import { NODE_KINDS, type BlueprintEdge, type BlueprintNode } from './grafo';

const painel = (nodes: BlueprintNode[], edges: [string, string][]): Dashboard => ({
  schemaVersion: 1, name: 'P', layout: { mode: 'grid', columns: 24, rowHeight: 16, gap: 8, breakpoints: {} }, widgets: [],
  blueprint: { nodes, edges: edges.map(([from, to]): BlueprintEdge => ({ from, to })) },
});
const no = (id: string, kind: BlueprintNode['kind'], extra: Partial<BlueprintNode> = {}): BlueprintNode => ({ id, kind, x: 0, y: 0, ...extra });

/** Efeitos que só registram; relógio falso que dispara à mão. */
function montar(doc: Dashboard, maxSteps = 200, vars: Record<string, Valor> = {}) {
  const chamadas: unknown[][] = [];
  const log: MotorLog[] = [];
  const variaveis = { ...vars };
  const relogios = new Map<number, { fn: () => void; ms: number }>();
  let proximo = 1;
  const efeitos: MotorEffects = {
    variables: () => variaveis,
    setVariable: (k, v) => { variaveis[k] = v; chamadas.push(['setVariable', k, v]); },
    widgetAction: (...a) => chamadas.push(['widgetAction', ...a]),
    visibility: (...a) => chamadas.push(['visibility', ...a]),
    openPopup: (r) => chamadas.push(['openPopup', r]),
    closePopup: (id) => chamadas.push(['closePopup', id]),
    navigate: (r) => chamadas.push(['navigate', r]),
    log: (e) => log.push(e),
  };
  const motor = new BlueprintMotor(doc, efeitos, {
    maxSteps,
    timers: { set: (fn, ms) => { const h = proximo++; relogios.set(h, { fn, ms }); return h; }, clear: (h) => { relogios.delete(h as number); } },
  });
  return { motor, chamadas, log, variaveis, relogios };
}

describe('motor do blueprint (RFC-004, seção 1.3)', () => {
  // Cenário: Clique abre detalhamento (spec blueprint, "Interações como grafo de nós").
  it('evento de widget passa pela condição e abre o popup só com resultado verdadeiro', () => {
    const doc = painel([
      no('n1', 'widget', { ref: 'w7' }), no('n2', 'condition', { expr: 'valor.total > 100000' }),
      no('n3', 'popup', { target: { type: 'dashboard', slot: 'detalhe', variables: { vendedor: 'valor.vendedor' } } }),
      no('n4', 'variable', { key: 'vendedor', expr: 'valor.vendedor' }),
    ], [['n1:select', 'n2:in'], ['n2:true', 'n3:open'], ['n2:false', 'n4:set']]);
    const m = montar(doc);
    m.motor.widgetEvent('w7', 'select', { vendedor: 'Ana', total: 150000 });
    expect(m.chamadas).toEqual([['openPopup', { kind: 'dashboard', nodeId: 'n3', slot: 'detalhe', variables: { vendedor: 'Ana' } }]]);
    m.motor.widgetEvent('w7', 'select', { vendedor: 'Bia', total: 10 });
    expect(m.chamadas.at(-1)).toEqual(['setVariable', 'vendedor', 'Bia']);
    // Evento de outro widget ou de outro nome não dispara nada.
    m.motor.widgetEvent('w1', 'select', {});
    m.motor.widgetEvent('w7', 'hover', {});
    expect(m.chamadas).toHaveLength(2);
  });

  it('condição segue por true só com verdadeiro exato; texto "true" vai por false', () => {
    const doc = painel([no('a', 'widget', { ref: 'w' }), no('c', 'condition', { expr: 'valor' }), no('t', 'visibility', { targets: ['x'] }),
      no('f', 'visibility', { targets: ['y'] })], [['a:e', 'c:in'], ['c:true', 't:show'], ['c:false', 'f:hide']]);
    const m = montar(doc);
    m.motor.widgetEvent('w', 'e', true);
    m.motor.widgetEvent('w', 'e', 'true');
    expect(m.chamadas).toEqual([['visibility', ['x'], 'show'], ['visibility', ['y'], 'hide']]);
  });

  it('transformar entrega o resultado; variável sem expressão grava o valor recebido e emite changed', () => {
    const doc = painel([no('a', 'widget', { ref: 'w' }), no('t', 'transform', { expr: 'maiusculas(valor.nome)' }),
      no('v', 'variable', { key: 'nome' }), no('b', 'widget', { ref: 'w2' })],
    [['a:e', 't:in'], ['t:out', 'v:set'], ['v:changed', 'b:destacar']]);
    const m = montar(doc);
    m.motor.widgetEvent('w', 'e', { nome: 'sul' });
    expect(m.chamadas).toEqual([['setVariable', 'nome', 'SUL'], ['widgetAction', 'w2', 'destacar', 'SUL']]);
  });

  it('a expressão enxerga as variáveis globais', () => {
    const doc = painel([no('a', 'widget', { ref: 'w' }), no('c', 'condition', { expr: 'variaveis.filial == "mga"' }),
      no('b', 'widget', { ref: 'k' })], [['a:e', 'c:in'], ['c:true', 'b:recarregar']]);
    const m = montar(doc, 200, { filial: 'mga' });
    m.motor.widgetEvent('w', 'e', null);
    expect(m.chamadas).toEqual([['widgetAction', 'k', 'recarregar', null]]);
  });

  // Cenário: Temporizador recarrega um cartão (spec blueprint, "Ação de recarregar").
  it('temporizador sem start ligado começa com o painel; start e stop controlam o outro', () => {
    const doc = painel([no('t1', 'timer', { intervalSeconds: 60 }), no('k', 'widget', { ref: 'kpi' }),
      no('t2', 'timer', { intervalSeconds: 30 }), no('a', 'widget', { ref: 'botao' })],
    [['t1:tick', 'k:recarregar'], ['a:click', 't2:start'], ['a:change', 't2:stop'], ['t2:tick', 'k:recarregar']]);
    const m = montar(doc);
    expect([...m.relogios.values()].map((r) => r.ms)).toEqual([60_000]);
    [...m.relogios.values()][0]!.fn();
    expect(m.chamadas).toEqual([['widgetAction', 'kpi', 'recarregar', null]]);
    m.motor.widgetEvent('botao', 'click');
    expect([...m.relogios.values()].map((r) => r.ms)).toEqual([60_000, 30_000]);
    m.motor.widgetEvent('botao', 'change');
    expect(m.relogios.size).toBe(1);
    m.motor.dispose();
    expect(m.relogios.size).toBe(0);
  });

  // Cenário: Navegação pelo hospedeiro.
  it('navegar entrega a rota e os parâmetros calculados; quem navega é o hospedeiro', () => {
    const doc = painel([no('a', 'widget', { ref: 'w' }),
      no('n', 'navigate', { target: { type: 'route', route: 'clientes.detalhe', params: { id: 'valor.cliente' } } })], [['a:e', 'n:go']]);
    const m = montar(doc);
    m.motor.widgetEvent('w', 'e', { cliente: 42 });
    expect(m.chamadas).toEqual([['navigate', { kind: 'route', route: 'clientes.detalhe', params: { id: 42 } }]]);
  });

  it('popup de grupo abre e fecha; ao fechar, emite closed', () => {
    const doc = painel([no('a', 'widget', { ref: 'w' }), no('p', 'popup', { target: { type: 'group', ref: 'g1' } }),
      no('v', 'variable', { key: 'aberto', expr: 'falso' })], [['a:open', 'p:open'], ['a:close', 'p:close'], ['p:closed', 'v:set']]);
    const m = montar(doc);
    m.motor.widgetEvent('w', 'open');
    m.motor.widgetEvent('w', 'close');
    m.motor.popupClosed('p');
    expect(m.chamadas).toEqual([['openPopup', { kind: 'group', nodeId: 'p', widgetId: 'g1' }], ['closePopup', 'p'], ['setVariable', 'aberto', false]]);
  });

  // Cenário: Mensagem de tempo real.
  it('mensagem de tempo real do widget sai pelo nó stream com a linha em valor', () => {
    const doc = painel([no('s', 'stream', { ref: 'telao' }), no('v', 'variable', { key: 'ultima', expr: 'valor.temperatura' })], [['s:message', 'v:set']]);
    const m = montar(doc);
    m.motor.streamMessage('telao', { temperatura: 21.5 });
    m.motor.streamMessage('outro', { temperatura: 99 });
    expect(m.chamadas).toEqual([['setVariable', 'ultima', 21.5]]);
  });

  // Cenário: Limite atingido (spec blueprint, "Execução limitada").
  it('para o disparo que passa do limite de passos, mostra o nó e continua utilizável', () => {
    // Laço pelo temporizador vira encadeamento longo num disparo só: n ligações em cadeia.
    const nos = [no('a', 'widget', { ref: 'w' }), ...Array.from({ length: 10 }, (_, i) => no(`t${i}`, 'transform', { expr: 'valor + 1' }))];
    const ligs: [string, string][] = [['a:e', 't0:in'], ...Array.from({ length: 9 }, (_, i): [string, string] => [`t${i}:out`, `t${i + 1}:in`])];
    nos.push(no('fim', 'variable', { key: 'x' }));
    ligs.push(['t9:out', 'fim:set']);
    const m = montar(painel(nos, ligs), 5);
    m.motor.widgetEvent('w', 'e', 0);
    expect(m.chamadas).toEqual([]);
    expect(m.log.filter((l) => l.type === 'limit')).toEqual([{ type: 'limit', trigger: 1, node: 't5', limit: 5 }]);
    // O próximo disparo começa do zero.
    const curto = montar(painel(nos, ligs), 11);
    curto.motor.widgetEvent('w', 'e', 0);
    expect(curto.chamadas).toEqual([['setVariable', 'x', 10]]);
  });

  it('erro de execução vai ao console e interrompe só aquele ramo', () => {
    const doc = painel([no('a', 'widget', { ref: 'w' }), no('t', 'transform', { expr: 'valor / 0' }),
      no('v', 'variable', { key: 'ok' })], [['a:e', 't:in'], ['a:e', 'v:set']]);
    const m = montar(doc);
    m.motor.widgetEvent('w', 'e', 3);
    expect(m.log.find((l) => l.type === 'error')).toMatchObject({ node: 't', reason: 'divisao-por-zero' });
    expect(m.chamadas).toEqual([['setVariable', 'ok', 3]]);
  });

  it('cada passo vai ao console com nó, porta e valor', () => {
    const doc = painel([no('a', 'widget', { ref: 'w' }), no('v', 'variable', { key: 'k' })], [['a:e', 'v:set']]);
    const m = montar(doc);
    m.motor.widgetEvent('w', 'e', 7);
    expect(m.log).toEqual([{ type: 'step', trigger: 1, node: 'v', port: 'set', value: 7 }]);
  });
});

// Tarefa 5.1: um teste por tipo de nó, com todas as entradas e saídas dele. O disparo vem de um nó `widget` ("a",
// evento "e" do widget "w"), exceto onde o próprio tipo é a origem.
describe('um teste por tipo de nó (add-blueprint, 5.1)', () => {
  const casos: Record<BlueprintNode['kind'], () => void> = {
    widget: () => {
      // Saída: evento do widget referenciado; entrada: ação no widget (aqui, recarregar o "x").
      const m = montar(painel([no('a', 'widget', { ref: 'w' }), no('b', 'widget', { ref: 'x' })], [['a:e', 'b:recarregar']]));
      m.motor.widgetEvent('outro', 'e', 1);
      expect(m.chamadas).toEqual([]);
      m.motor.widgetEvent('w', 'e', { id: 1 });
      expect(m.chamadas).toEqual([['widgetAction', 'x', 'recarregar', { id: 1 }]]);
    },
    condition: () => {
      const m = montar(painel([no('a', 'widget', { ref: 'w' }), no('c', 'condition', { expr: 'valor > 10' }),
        no('t', 'variable', { key: 'sim' }), no('f', 'variable', { key: 'nao' })], [['a:e', 'c:in'], ['c:true', 't:set'], ['c:false', 'f:set']]));
      m.motor.widgetEvent('w', 'e', 11);
      m.motor.widgetEvent('w', 'e', 3);
      // O valor que segue é o que chegou, não o resultado da condição.
      expect(m.chamadas).toEqual([['setVariable', 'sim', 11], ['setVariable', 'nao', 3]]);
    },
    transform: () => {
      const m = montar(painel([no('a', 'widget', { ref: 'w' }), no('t', 'transform', { expr: 'valor.total * 2' }),
        no('v', 'variable', { key: 'dobro' })], [['a:e', 't:in'], ['t:out', 'v:set']]));
      m.motor.widgetEvent('w', 'e', { total: 21 });
      expect(m.chamadas).toEqual([['setVariable', 'dobro', 42]]);
    },
    variable: () => {
      const m = montar(painel([no('a', 'widget', { ref: 'w' }), no('v', 'variable', { key: 'filial', expr: 'maiusculas(valor)' }),
        no('d', 'variable', { key: 'eco' })], [['a:e', 'v:set'], ['v:changed', 'd:set']]));
      m.motor.widgetEvent('w', 'e', 'mga');
      expect(m.chamadas).toEqual([['setVariable', 'filial', 'MGA'], ['setVariable', 'eco', 'MGA']]);
    },
    timer: () => {
      const m = montar(painel([no('a', 'widget', { ref: 'w' }), no('b', 'widget', { ref: 'p' }), no('t', 'timer', { intervalSeconds: 30 }),
        no('k', 'widget', { ref: 'x' })], [['a:e', 't:start'], ['b:e', 't:stop'], ['t:tick', 'k:recarregar']]));
      expect(m.relogios.size).toBe(0);
      m.motor.widgetEvent('w', 'e');
      expect([...m.relogios.values()].map((r) => r.ms)).toEqual([30_000]);
      [...m.relogios.values()][0]!.fn();
      expect(m.chamadas).toEqual([['widgetAction', 'x', 'recarregar', null]]);
      m.motor.widgetEvent('p', 'e');
      expect(m.relogios.size).toBe(0);
    },
    visibility: () => {
      const m = montar(painel([no('a', 'widget', { ref: 'w' }), no('v', 'visibility', { targets: ['x', 'y'] })],
        [['a:show', 'v:show'], ['a:hide', 'v:hide'], ['a:toggle', 'v:toggle']]));
      for (const e of ['show', 'hide', 'toggle']) m.motor.widgetEvent('w', e);
      expect(m.chamadas).toEqual([['visibility', ['x', 'y'], 'show'], ['visibility', ['x', 'y'], 'hide'], ['visibility', ['x', 'y'], 'toggle']]);
    },
    popup: () => {
      const m = montar(painel([no('a', 'widget', { ref: 'w' }), no('p', 'popup', { target: { type: 'group', ref: 'g' } }),
        no('d', 'popup', { target: { type: 'dashboard', slot: 'detalhe', variables: { id: 'valor.id' } } }), no('v', 'variable', { key: 'fechou' })],
      [['a:abrir', 'p:open'], ['a:abrir', 'd:open'], ['a:fechar', 'p:close'], ['p:closed', 'v:set']]));
      m.motor.widgetEvent('w', 'abrir', { id: 7 });
      m.motor.widgetEvent('w', 'fechar');
      m.motor.popupClosed('p');
      expect(m.chamadas).toEqual([
        ['openPopup', { kind: 'group', nodeId: 'p', widgetId: 'g' }],
        ['openPopup', { kind: 'dashboard', nodeId: 'd', slot: 'detalhe', variables: { id: 7 } }],
        ['closePopup', 'p'],
        ['setVariable', 'fechou', null],
      ]);
    },
    navigate: () => {
      const m = montar(painel([no('a', 'widget', { ref: 'w' }), no('r', 'navigate', { target: { type: 'route', route: 'clientes', params: { id: 'valor.id' } } }),
        no('d', 'navigate', { target: { type: 'dashboard', slot: 'home', variables: { filial: '"mga"' } } })], [['a:e', 'r:go'], ['a:e', 'd:go']]));
      m.motor.widgetEvent('w', 'e', { id: 9 });
      expect(m.chamadas).toEqual([
        ['navigate', { kind: 'route', route: 'clientes', params: { id: 9 } }],
        ['navigate', { kind: 'dashboard', slot: 'home', variables: { filial: 'mga' } }],
      ]);
    },
    stream: () => {
      const m = montar(painel([no('s', 'stream', { ref: 'w' }), no('v', 'variable', { key: 'ultimo', expr: 'valor.pedidos' })], [['s:message', 'v:set']]));
      m.motor.streamMessage('outro', { pedidos: 1 });
      m.motor.streamMessage('w', { pedidos: 3415 });
      expect(m.chamadas).toEqual([['setVariable', 'ultimo', 3415]]);
    },
  };

  it('cobre todos os tipos de nó', () => {
    // A paleta não lista `widget` (o nó sai da lista de widgets do painel).
    expect(Object.keys(casos).sort()).toEqual([...NODE_KINDS, 'widget'].sort());
  });
  it.each(Object.entries(casos))('%s', (_tipo, caso) => caso());
});
