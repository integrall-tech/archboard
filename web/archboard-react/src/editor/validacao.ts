// Validação antes de publicar (tarefa 6.2; spec designer, "Publicação validada e com destino"). O núcleo
// valida o documento e as regras do tenant; o que depende do contrato dos widgets (dataset e campos
// obrigatórios, variáveis dos controles) só o registro do cliente conhece, e é conferido aqui.
import type { DatasetInfo } from '../api/tipos';
import type { WidgetDefinition } from '../contrato/widget';
import type { Dashboard } from '../modelo';
import { orphanNodes, portsOf, splitEnd } from '../blueprint/grafo';

/** Problema que impede a publicação. `widgetId` leva ao widget; `key` é a mensagem nos pacotes de idioma. */
export interface Problem {
  key: string;
  params?: Record<string, string | number>;
  widgetId?: string;
}

// A mesma forma que o visualizador resolve (visualizador/variaveis.ts): espaços em volta e caminho com pontos.
const REFERENCIA = /^\{\{\s*([A-Za-z_][A-Za-z0-9_.]*)\s*\}\}$/;

interface Registry { get(type: string): WidgetDefinition | undefined }

export function validateForPublish(doc: Dashboard, registry: Registry, datasets: readonly DatasetInfo[] | undefined): Problem[] {
  const out: Problem[] = [];
  const variables = new Set((doc.variables ?? []).map((v) => v.key));
  // Widgets que são origem de uma ligação do blueprint (o nó widget com uma aresta saindo de uma porta dele).
  const refDoNo = new Map((doc.blueprint?.nodes ?? []).filter((n) => n.kind === 'widget').map((n) => [n.id, (n as { ref?: string }).ref]));
  const acionaOBlueprint = new Set((doc.blueprint?.edges ?? []).map((e) => refDoNo.get(splitEnd(e.from)?.node ?? '')).filter((r): r is string => !!r));
  const periodos = new Set((doc.variables ?? []).filter((v) => v.type === 'dateRange').map((v) => v.key));
  // Parâmetro pode pegar a parte de um período ({{periodo.inicio}}), como o visualizador resolve (spec designer,
  // "Parâmetro com a parte de um período"); qualquer outro caminho é variável que não existe.
  const existe = (ref: string): boolean => {
    if (variables.has(ref)) return true;
    const [chave, ...resto] = ref.split('.');
    return resto.length === 1 && periodos.has(chave!) && (resto[0] === 'inicio' || resto[0] === 'fim');
  };
  for (const w of doc.widgets ?? []) {
    const def = registry.get(w.type);
    if (!def) { out.push({ key: 'validacao.tipo-desconhecido', params: { type: w.type }, widgetId: w.id }); continue; }
    const required = (def.dataContract?.roles ?? []).filter((r) => r.required);
    const key = w.data?.dataset;
    if (!key) {
      if (required.length > 0) out.push({ key: 'validacao.sem-dataset', widgetId: w.id });
    } else {
      const dataset = datasets?.find((d) => d.key === key);
      if (datasets && !dataset) out.push({ key: 'validacao.dataset-desconhecido', params: { dataset: key }, widgetId: w.id });
      for (const r of required) {
        if (!w.data?.mapping?.[r.key]) out.push({ key: 'validacao.sem-campo', params: { role: r.key }, widgetId: w.id });
      }
      for (const p of dataset?.params ?? []) {
        const v = (w.data?.params as Record<string, unknown> | undefined)?.[p.name];
        if (p.required && (v === undefined || v === '')) out.push({ key: 'validacao.sem-parametro', params: { param: p.name }, widgetId: w.id });
      }
      for (const v of Object.values(w.data?.params ?? {})) {
        const ref = typeof v === 'string' ? REFERENCIA.exec(v)?.[1] : undefined;
        if (ref && !existe(ref)) out.push({ key: 'validacao.variavel-desconhecida', params: { variable: ref }, widgetId: w.id });
      }
    }
    if (def.category === 'control') {
      const variable = (w.props as Record<string, unknown> | undefined)?.variable;
      // Controle sem variável vale quando um evento dele aciona o blueprint (o botão que só navega, por exemplo).
      if (typeof variable !== 'string' || !variable) {
        if (!acionaOBlueprint.has(w.id)) out.push({ key: 'validacao.controle-sem-variavel', widgetId: w.id });
      }
      else if (!variables.has(variable)) out.push({ key: 'validacao.variavel-desconhecida', params: { variable }, widgetId: w.id });
    }
    for (const i of w.interactions ?? []) {
      if (!variables.has(i.variable)) out.push({ key: 'validacao.variavel-desconhecida', params: { variable: i.variable }, widgetId: w.id });
    }
  }
  for (const f of doc.filters ?? []) {
    if (!variables.has(f.variable)) out.push({ key: 'validacao.filtro-sem-variavel', params: { variable: f.variable } });
  }
  // Blueprint (RFC-004, seção 1.3): nó órfão bloqueia a publicação, e porta de nó widget só a que a definição
  // declara. O núcleo confere o resto, mas não conhece as definições de widget.
  for (const node of orphanNodes(doc)) out.push({ key: 'validacao.blueprint.orfao', params: { node } });
  const nodes = new Map((doc.blueprint?.nodes ?? []).map((n) => [n.id, n]));
  for (const e of doc.blueprint?.edges ?? []) {
    for (const [end, input] of [[e.from, false], [e.to, true]] as const) {
      const s = splitEnd(end);
      const n = s && nodes.get(s.node);
      if (!s || !n || n.kind !== 'widget') continue;
      const ports = portsOf(n, doc, registry);
      if (ports.inputs.length + ports.outputs.length === 0) continue;
      if (!(input ? ports.inputs : ports.outputs).includes(s.port)) out.push({ key: 'validacao.blueprint.porta', params: { node: s.node, port: s.port } });
    }
  }
  return out;
}

/**
 * Violações do núcleo (`problem+json` com `violations`, 422) como problemas da lista. O caminho
 * `$.widgets[n]...` aponta o widget; o código vira a mensagem `validacao.servidor` quando não há uma própria.
 */
export function problemsFromViolations(doc: Dashboard, violations: unknown): Problem[] {
  if (!Array.isArray(violations)) return [];
  return violations.map((v) => {
    const o = (v ?? {}) as Record<string, unknown>;
    const path = typeof o.path === 'string' ? o.path : '';
    const index = /^\$\.widgets\[(\d+)\]/.exec(path)?.[1];
    const widgetId = index === undefined ? undefined : doc.widgets?.[Number(index)]?.id;
    const params: Record<string, string | number> = { code: String(o.code ?? ''), path };
    for (const [k, x] of Object.entries(o)) if (k !== 'code' && k !== 'path' && (typeof x === 'string' || typeof x === 'number')) params[k] = x;
    // Mensagem própria para o que o autor resolve sozinho.
    if (o.code === 'widget.iframe.origin') return { key: 'validacao.iframe-origem', params, widgetId };
    return { key: 'validacao.servidor', params, widgetId };
  });
}
