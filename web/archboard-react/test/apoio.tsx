// Apoio dos testes de componente: provider com Mantine e widgets de teste.
import type { ReactNode } from 'react';
import { DEFAULT_THEME, MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../src/provider/ArchBoardProvider';
import type { ResolvedTheme, WidgetDefinition, WidgetRenderProps } from '../src/contrato/widget';
import type { AnyWidgetDefinition } from '../src/registro/registro';
import { resolveTheme } from '../src/tema/resolver';

export const TEMA: ResolvedTheme = resolveTheme({ scheme: 'light' }, 'light', DEFAULT_THEME);

export function definicao<P extends Record<string, unknown>>(
  type: string,
  render: (p: WidgetRenderProps<P>) => ReactNode,
  extra: Partial<WidgetDefinition<P>> = {},
): WidgetDefinition<P> {
  return {
    type, typeVersion: 1, name: { 'pt-BR': type }, category: 'content', icon: 'box',
    defaultSize: { grid: { w: 6, h: 6 }, canvas: { w: 300, h: 200 } },
    minSize: { grid: { w: 2, h: 2 }, canvas: { w: 100, h: 60 } },
    defaultProps: {} as P, platforms: ['web'], actions: [], events: [],
    configSchema: { tabs: [] }, aiDescription: { 'pt-BR': type },
    render: render as WidgetDefinition<P>['render'],
    ...extra,
  };
}

export function comProvider(ui: ReactNode, widgets: readonly AnyWidgetDefinition[] = [], locale = 'pt-BR') {
  return (
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api" locale={locale} widgets={widgets}>{ui}</ArchBoardProvider>
    </MantineProvider>
  );
}
