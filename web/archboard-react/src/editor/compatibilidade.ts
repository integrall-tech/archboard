// Datasets compatíveis com o widget (tarefa 4.2; spec designer, "Datasets compatíveis com o widget"): o
// contrato de saída do dataset precisa ter campo para cada papel obrigatório do widget.
import type { DatasetInfo } from '../api/tipos';
import type { DataContract } from '../contrato/widget';
import type { DashboardVariable, DashboardWidget } from '../modelo';

type RoleType = DataContract['roles'][number]['type'];
type OutputField = DatasetInfo['output'][number];

/** Papel do campo de saída que serve a um tipo de papel do widget: dimensão aceita tempo. */
export function accepts(type: RoleType, field: OutputField): boolean {
  if (type === 'measure') return field.role === 'measure';
  if (type === 'time') return field.role === 'time';
  return field.role === 'dimension' || field.role === 'time';
}

export function fieldsFor(type: RoleType, dataset: DatasetInfo): string[] {
  return dataset.output.filter((f) => accepts(type, f)).map((f) => f.field);
}

/** Sem contrato (ex.: tabela), todo dataset serve. */
export function isCompatible(contract: DataContract | undefined, dataset: DatasetInfo): boolean {
  return (contract?.roles ?? []).filter((r) => r.required).every((r) => fieldsFor(r.type, dataset).length > 0);
}

/** Ligação inicial: para cada papel, o primeiro campo compatível ainda não usado. */
export function autoMapping(contract: DataContract | undefined, dataset: DatasetInfo): Record<string, string> {
  const used = new Set<string>();
  const mapping: Record<string, string> = {};
  for (const role of contract?.roles ?? []) {
    const field = fieldsFor(role.type, dataset).find((f) => !used.has(f));
    if (!field) continue;
    used.add(field);
    mapping[role.key] = field;
  }
  return mapping;
}

/** Parâmetros iniciais: cada parâmetro com variável global de mesmo nome recebe `{{nome}}`. */
export function autoParams(dataset: DatasetInfo, variables: readonly DashboardVariable[] | undefined): Record<string, string> {
  const keys = new Set((variables ?? []).map((v) => v.key));
  return Object.fromEntries(dataset.params.filter((p) => keys.has(p.name)).map((p) => [p.name, `{{${p.name}}}`]));
}

type WidgetData = NonNullable<DashboardWidget['data']>;
type Param = DatasetInfo['params'][number];

/** O valor escolhido ainda cabe no parâmetro: com opções declaradas, só as da lista (referência a variável sempre cabe). */
function fits(param: Param, value: unknown): boolean {
  if (!param.options?.length || (typeof value === 'string' && value.includes('{{'))) return true;
  const allowed = new Set(param.options.map((o) => o.value));
  const chosen = Array.isArray(value) ? value : param.type === 'stringList' ? String(value).split(',').map((v) => v.trim()) : [value];
  return chosen.every((v) => allowed.has(String(v)));
}

/**
 * Troca do dataset de um widget que já tinha outro (spec designer, "Troca de dataset"): o parâmetro de mesmo nome e tipo
 * mantém o valor, e o papel mantém o campo de mesmo nome. Papel opcional que o autor deixou vazio continua vazio.
 */
export function switchDataset(contract: DataContract | undefined, from: { data: WidgetData; dataset: DatasetInfo | undefined } | undefined,
  to: DatasetInfo, variables: readonly DashboardVariable[] | undefined): WidgetData {
  const params: Record<string, unknown> = autoParams(to, variables);
  const auto = autoMapping(contract, to);
  if (!from?.dataset) return { dataset: to.key, params, mapping: auto } as WidgetData;
  const before = (from.data.params ?? {}) as Record<string, unknown>;
  for (const p of to.params) {
    const same = from.dataset.params.some((x) => x.name === p.name && x.type === p.type);
    if (same && before[p.name] !== undefined && fits(p, before[p.name])) params[p.name] = before[p.name];
  }
  const old = from.data.mapping ?? {};
  const mapping: Record<string, string> = {};
  for (const role of contract?.roles ?? []) {
    const available = fieldsFor(role.type, to);
    const kept = (old[role.key] ?? '').split(',').map((f) => f.trim()).filter((f) => available.includes(f));
    if (kept.length > 0) mapping[role.key] = kept.join(',');
  }
  const used = new Set(Object.values(mapping).flatMap((f) => f.split(',')));
  for (const role of contract?.roles ?? []) {
    if (mapping[role.key] || (!role.required && !old[role.key])) continue;
    const field = [auto[role.key], ...fieldsFor(role.type, to)].find((f) => f && !used.has(f));
    if (!field) continue;
    used.add(field);
    mapping[role.key] = field;
  }
  return { dataset: to.key, params, mapping } as WidgetData;
}
