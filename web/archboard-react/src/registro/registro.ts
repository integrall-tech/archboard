// Registro de widgets (tarefa 2.2). Um por provider: o catálogo do pacote mais os widgets do
// hospedeiro, sem estado global. Widget de terceiro entra pelo mesmo contrato e é exibido igual.
import type { WidgetDefinition } from '../contrato/widget';

/** Erros de programação do hospedeiro ao registrar; códigos estáveis, sem texto de tela. */
export const REGISTRY_ERROR = {
  DUPLICATE: 'archboard.widget.duplicate-type',
  INVALID: 'archboard.widget.invalid-definition',
} as const;

export class WidgetRegistryError extends Error {
  override readonly name = 'WidgetRegistryError';
  constructor(readonly code: string, readonly type: string, readonly reason?: string) {
    super(`${code}: ${type}${reason ? ` (${reason})` : ''}`);
  }
}

// eslint-disable-next-line @typescript-eslint/no-explicit-any
export type AnyWidgetDefinition = WidgetDefinition<any>;

export interface WidgetRegistry {
  get(type: string): AnyWidgetDefinition | undefined;
  has(type: string): boolean;
  list(): readonly AnyWidgetDefinition[];
}

const TYPE = /^[a-z][a-z0-9-]*(\.[a-z][a-z0-9-]*)*$/;

function check(d: AnyWidgetDefinition): void {
  const type = typeof d?.type === 'string' ? d.type : String(d?.type);
  const fail = (reason: string) => { throw new WidgetRegistryError(REGISTRY_ERROR.INVALID, type, reason); };
  if (!TYPE.test(type)) fail('type');
  if (!Number.isInteger(d.typeVersion) || d.typeVersion < 1) fail('typeVersion');
  if (typeof d.render !== 'function' && (typeof d.render !== 'object' || d.render === null)) fail('render');
  if (!Array.isArray(d.platforms) || !d.platforms.includes('web')) fail('platforms');
}

/**
 * O tipo é a chave. Repetir um tipo, inclusive um do catálogo, é recusado: trocar um widget do
 * catálogo em silêncio mudaria painéis publicados. Widget próprio usa tipo próprio (ex.: "vendax.mapa-rota").
 */
export function createWidgetRegistry(...groups: readonly (readonly AnyWidgetDefinition[])[]): WidgetRegistry {
  const byType = new Map<string, AnyWidgetDefinition>();
  for (const group of groups) {
    for (const d of group) {
      check(d);
      if (byType.has(d.type)) throw new WidgetRegistryError(REGISTRY_ERROR.DUPLICATE, d.type);
      byType.set(d.type, d);
    }
  }
  const all = Object.freeze([...byType.values()]);
  return {
    get: (type) => byType.get(type),
    has: (type) => byType.has(type),
    list: () => all,
  };
}
