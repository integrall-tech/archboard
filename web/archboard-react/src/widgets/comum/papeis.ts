// Ligação dos campos (RFC-003, seção 4.1; spec widgets, "Ligação dos campos"). O invólucro resolve os
// papéis do dataContract com o data.mapping do painel e entrega o resultado em data.mapping.
import type { DataContract, RoleMapping, WidgetData } from '../../contrato/widget';

export interface ResolvedRoles {
  mapping: RoleMapping;
  /** Papéis obrigatórios sem campo correspondente nos dados. */
  missing: readonly string[];
}

/** Campos presentes nos dados: os declarados na resposta e os da primeira linha. */
function presentFields(data: WidgetData): Set<string> {
  const set = new Set<string>();
  for (const f of data.fields ?? []) set.add(f.field);
  const first = data.rows?.[0];
  if (first) for (const k of Object.keys(first)) set.add(k);
  return set;
}

/**
 * Papel ligado usa o campo indicado (vários, separados por vírgula, em papel `multiple`); sem ligação,
 * o campo de mesmo nome do papel. Campo que não está nos dados é descartado.
 */
export function resolveRoles(
  contract: DataContract | undefined,
  binding: Readonly<Record<string, string>> | undefined,
  data: WidgetData,
): ResolvedRoles {
  const present = presentFields(data);
  const mapping: Record<string, readonly string[]> = {};
  const missing: string[] = [];
  for (const role of contract?.roles ?? []) {
    const raw = binding?.[role.key];
    const asked = typeof raw === 'string' && raw.trim() !== ''
      ? raw.split(',').map((s) => s.trim()).filter(Boolean)
      : [role.key];
    const fields = (role.multiple ? asked : asked.slice(0, 1)).filter((f) => present.has(f));
    mapping[role.key] = fields;
    if (role.required && fields.length === 0) missing.push(role.key);
  }
  return { mapping, missing };
}

/** Primeiro campo do papel, ou undefined. */
export function fieldOf(data: WidgetData, role: string): string | undefined {
  return data.mapping?.[role]?.[0];
}

/** Todos os campos do papel. */
export function fieldsOf(data: WidgetData, role: string): readonly string[] {
  return data.mapping?.[role] ?? [];
}

/** Unidade declarada do campo (ex.: "BRL"). */
export function unitOf(data: WidgetData, field: string | undefined): string | undefined {
  if (!field) return undefined;
  const u = data.fields?.find((f) => f.field === field)?.unit;
  return typeof u === 'string' && u !== '' ? u : undefined;
}
