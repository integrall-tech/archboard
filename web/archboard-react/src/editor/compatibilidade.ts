// Datasets compatíveis com o widget (tarefa 4.2; spec designer, "Datasets compatíveis com o widget"): o
// contrato de saída do dataset precisa ter campo para cada papel obrigatório do widget.
import type { DatasetInfo } from '../api/tipos';
import type { DataContract } from '../contrato/widget';
import type { DashboardVariable } from '../modelo';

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
