// Montagem das definições do catálogo: textos por chave de mensagem (nome, descrição para a IA,
// papéis, campos do painel direito), plataformas e os campos comuns de aparência.
import type { ComponentType } from 'react';
import nativos from '../../modelo/gerado/plataformas-flutter.json';
import type { ConfigField, DataContract, EventSpec, Size, WidgetCategory, WidgetDefinition, WidgetRenderProps } from '../../contrato/widget';

type Role = DataContract['roles'][number];

/** Papel do dataContract com o rótulo pela chave `widget.papel.<key>`. */
export function role(key: string, type: Role['type'], required: boolean, multiple = false): Role {
  return { key, label: `widget.papel.${key}`, type, required, ...(multiple ? { multiple } : {}) };
}

/** Tipos com versão nativa no `archboard_flutter` (`schema/plataformas/flutter.json`; ADR-014). */
const NO_FLUTTER: ReadonlySet<string> = new Set(nativos.tipos);

/** Onde o widget do catálogo tem implementação: sempre na web e, se houver versão nativa, no Flutter. */
export function platformsOf(type: string): ('web' | 'flutter')[] {
  return NO_FLUTTER.has(type) ? ['web', 'flutter'] : ['web'];
}

const fmtOptions = (['number', 'integer', 'currency', 'percent', 'compact'] as const)
  .map((v) => ({ value: v, label: `widget.formato.${v}` }));

export const FIELD = {
  title: { path: 'title', label: 'widget.config.titulo', kind: 'text' } as ConfigField,
  format: { path: 'format', label: 'widget.config.formato', kind: 'format', options: fmtOptions } as ConfigField,
  decimals: { path: 'decimals', label: 'widget.config.casas', kind: 'number' } as ConfigField,
  aggregate: {
    path: 'aggregate', label: 'widget.config.agregacao', kind: 'select',
    options: [{ value: 'sum', label: 'widget.agregacao.sum' }, { value: 'first', label: 'widget.agregacao.first' }],
  } as ConfigField,
};

export const SELECT_EVENT: EventSpec = { name: 'select', label: 'widget.evento.select' };

export interface CatalogWidget<P> {
  type: string;
  category: WidgetCategory;
  icon: string;
  defaultSize: { grid: Size; canvas: Size };
  minSize: { grid: Size; canvas: Size };
  defaultProps: P;
  roles?: DataContract['roles'];
  fields: readonly ConfigField[];
  events?: readonly EventSpec[];
  acceptsStream?: boolean;
  render: ComponentType<WidgetRenderProps<P>>;
}

export function catalogWidget<P>(w: CatalogWidget<P>): WidgetDefinition<P> {
  return {
    type: w.type,
    typeVersion: 1,
    name: `widget.tipo.${w.type}`,
    category: w.category,
    icon: w.icon,
    defaultSize: w.defaultSize,
    minSize: w.minSize,
    defaultProps: w.defaultProps,
    ...(w.roles ? { dataContract: { roles: w.roles } } : {}),
    ...(w.acceptsStream ? { acceptsStream: true } : {}),
    platforms: platformsOf(w.type),
    actions: [],
    events: w.events ?? [],
    configSchema: { tabs: [{ key: 'aparencia', label: 'widget.config.aparencia', fields: w.fields }] },
    aiDescription: `widget.ia.${w.type}`,
    render: w.render,
  };
}
