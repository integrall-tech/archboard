// Amostra de cada widget do catálogo para o teste visual (tarefa 6.1): props, ligação e linhas, com os
// dados falsos do protótipo sempre que cabem.
import fixtures from '../../../../prototype/fixtures.json';

export interface Amostra {
  props: Record<string, unknown>;
  mapping?: Record<string, string>;
  fields?: { field: string; unit?: string }[];
  rows?: Record<string, unknown>[];
}

const brl = (...f: string[]) => f.map((field) => ({ field, unit: 'BRL' }));
const k = fixtures.kpis;
const metas = { fields: [{ field: 'supervisor' }, ...brl('realizado', 'meta')], rows: fixtures.metas };
const porDia = { fields: [{ field: 'dia' }, ...brl('valor')], rows: fixtures.porDia };
const porFamilia = { fields: [{ field: 'familia' }, ...brl('valor')], rows: fixtures.porFamilia };
const ranking = { fields: [{ field: 'vendedor' }, ...brl('total')], rows: fixtures.ranking };
const moeda = { format: 'currency', decimals: 0 };

export const AMOSTRAS: Record<string, Amostra> = {
  'kpi-card': { props: { title: 'Faturamento', ...moeda, compareLabel: 'vs. outubro' }, mapping: { value: 'total', compare: 'anterior' },
    fields: brl('total', 'anterior'), rows: [{ total: k.faturamento.valor, anterior: k.faturamento.valor / 1.084 }] },
  counter: { props: { title: 'Pedidos hoje' }, mapping: { value: 'pedidos' }, fields: [{ field: 'pedidos' }], rows: [{ pedidos: k.pedidos.valor }] },
  gauge: { props: { title: 'Meta do mês', ...moeda }, mapping: { value: 'realizado', target: 'meta' }, ...metas },
  'ring-progress': { props: { title: 'Meta do mês', ...moeda }, mapping: { value: 'realizado', target: 'meta' }, ...metas },
  'goal-bar': { props: { title: 'Meta e esperado até hoje', ...moeda }, mapping: { value: 'realizado', target: 'meta', expected: 'esperado' },
    fields: brl('realizado', 'meta', 'esperado'), rows: [fixtures.metaComEsperado] },
  line: { props: { title: 'Faturamento por dia', ...moeda },mapping: { category: 'dia', value: 'valor' }, ...porDia },
  area: { props: { title: 'Faturamento por dia', ...moeda, smooth: true }, mapping: { category: 'dia', value: 'valor' }, ...porDia },
  column: { props: { title: 'Vendas por família', ...moeda }, mapping: { category: 'familia', value: 'valor' }, ...porFamilia },
  bar: { props: { title: 'Meta por supervisor', ...moeda }, mapping: { category: 'supervisor', value: 'realizado', target: 'meta' }, ...metas },
  stacked: { props: { title: 'Realizado e meta', ...moeda }, mapping: { category: 'supervisor', value: 'realizado,meta' }, ...metas },
  grouped: { props: { title: 'Realizado e meta', ...moeda }, mapping: { category: 'supervisor', value: 'realizado,meta' }, ...metas },
  pie: { props: { title: 'Vendas por família', ...moeda, legend: 'false' }, mapping: { category: 'familia', value: 'valor' }, ...porFamilia },
  donut: { props: { title: 'Vendas por família', ...moeda, legend: 'false' }, mapping: { category: 'familia', value: 'valor' }, ...porFamilia },
  radar: { props: { title: 'Realizado e meta', ...moeda }, mapping: { category: 'supervisor', value: 'realizado,meta' }, ...metas },
  scatter: { props: { title: 'Meta × realizado', ...moeda }, mapping: { x: 'meta', y: 'realizado', series: 'supervisor' }, ...metas },
  funnel: { props: { title: 'Vendas por família', ...moeda }, mapping: { category: 'familia', value: 'valor' }, ...porFamilia },
  combo: { props: { title: 'Realizado e meta', ...moeda }, mapping: { category: 'supervisor', value: 'realizado', line: 'meta' }, ...metas },
  'data-table': { props: { title: 'Vendedores', pageSize: 5, columns: [{ field: 'vendedor', label: 'Vendedor' }, { field: 'total', label: 'Total', format: 'currency' }] }, ...ranking },
  ranking: { props: { title: 'Ranking de vendedores', format: 'compact', decimals: 0 }, mapping: { category: 'vendedor', value: 'total' }, ...ranking },
  pivot: { props: { title: 'Família por filial', format: 'compact', decimals: 0 }, mapping: { rows: 'familia', columns: 'filial', value: 'valor' },
    fields: [{ field: 'familia' }, { field: 'filial' }, ...brl('valor')],
    rows: fixtures.porFamilia.flatMap((p) => fixtures.filiais.filter((f) => f.id !== 'todas').map((f) => ({ familia: p.familia, filial: f.nome, valor: p.valor * f.fator }))) },
  'rich-text': { props: { title: 'Avisos', content: '### Metas de novembro\nVendas **acima** da _meta_ em duas equipes.\n\n- Norte: 86%\n- Sul: 95%\n\nVeja [o manual](https://exemplo.com.br/manual).' } },
  'date-time': { props: { display: 'datetime' } },
  // O arquivo vem do fetch da página de amostras (main.tsx), desenhado em canvas.
  image: { props: { asset: 'amostra', alt: 'Amostra', fit: 'contain' } },
  // Sem origens permitidas na página de amostras: o estado bloqueado, sem rede.
  iframe: { props: { url: 'https://relatorios.exemplo.com.br/painel' } },
  marquee: { props: { text: 'Promoção de bebidas até sexta · Frios com 10% de desconto' } },
  // Telão (add-free-canvas): sem dados.
  'panel-title': { props: { title: 'Distribuidora Aurora · vendas ao vivo', subtitle: 'Novembro de 2026', clock: true } },
  frame: { props: { title: 'Equipe Norte', borderColor: '#1c7ed6', borderWidth: 2, radius: 12 } },
  backdrop: { props: { fill: { type: 'linear', angle: 135, stops: ['#0b1d2a', '#081318'] }, opacity: 1 } },
  select: { props: { label: 'Filial', variable: 'filial', value: 'mga', options: fixtures.filiais.map((f) => ({ value: f.id, label: f.nome })) } },
  'date-range': { props: { label: 'Período', variable: 'periodo', value: 'thisMonth' } },
  search: { props: { label: 'Vendedor', variable: 'vendedor', value: 'Ana', placeholder: 'Nome do vendedor' } },
  button: { props: { label: 'Só Maringá', variable: 'filial', value: 'mga' } },
  switch: { props: { label: 'Só clientes ativos', variable: 'ativos', value: true } },
  // Estruturas sem filhos: a amostra mostra a moldura, as abas e os controles do carrossel.
  container: { props: { title: 'Detalhe do mês' } },
  group: { props: {} },
  tabs: { props: { tabs: [{ key: 'vendas', label: 'Vendas' }, { key: 'metas', label: 'Metas' }], defaultTab: 'vendas' } },
  carousel: { props: { pages: [{ key: 'p1' }, { key: 'p2' }, { key: 'p3' }], intervalSeconds: 8 } },
  'choropleth-br': { props: { title: 'Vendas por UF', ...moeda }, mapping: { region: 'uf', value: 'total' }, fields: [{ field: 'uf' }, ...brl('total')],
    rows: [{ uf: 'PR', total: 744894 }, { uf: 'SC', total: 213000 }, { uf: 'SP', total: 180400 }, { uf: 'RS', total: 98000 }, { uf: 'MS', total: 48000 }] },
};
