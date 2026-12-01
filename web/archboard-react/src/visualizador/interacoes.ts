// Filtro cruzado sem blueprint (RFC-004, seção 1.2; spec viewer, "Filtro cruzado no visualizador"): o
// evento do widget grava o `value` na variável de `interactions`, como escolha do usuário; o mesmo valor
// de novo limpa a escolha.
import type { DashboardWidget } from '../modelo';

type Escolhas = Readonly<Record<string, unknown>>;

const igual = (a: unknown, b: unknown) => JSON.stringify(a) === JSON.stringify(b);

/** Escolhas do usuário depois do evento, ou as mesmas quando o widget não liga esse evento. */
export function applyInteraction(widget: DashboardWidget | undefined, event: string, payload: unknown, control: Escolhas): Escolhas {
  const ligacoes = (widget?.interactions ?? []).filter((i) => i.event === event);
  if (ligacoes.length === 0) return control;
  const value = payload && typeof payload === 'object' && 'value' in payload ? (payload as { value: unknown }).value : undefined;
  if (value === undefined) return control;
  const next: Record<string, unknown> = { ...control };
  for (const { variable } of ligacoes) {
    if (Object.prototype.hasOwnProperty.call(next, variable) && igual(next[variable], value)) delete next[variable];
    else next[variable] = value;
  }
  return next;
}
