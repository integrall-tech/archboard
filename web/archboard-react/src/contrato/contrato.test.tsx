// Tarefa 2.1: o contrato de widget (RFC-003, seção 3) em tipos.
import { describe, expect, expectTypeOf, it } from 'vitest';
import type { ComponentType } from 'react';
import type { DataContract, ConfigSchema, WidgetData, WidgetDefinition, WidgetRenderProps } from './widget';
import { resolveText } from './texto';
import { createTranslator } from '../i18n/i18n';

describe('contrato de widget (tarefa 2.1)', () => {
  it('o render recebe props tipadas, dados, tamanho, tema, modo e emit', () => {
    type P = { titulo: string };
    expectTypeOf<WidgetDefinition<P>['render']>().toEqualTypeOf<ComponentType<WidgetRenderProps<P>>>();
    expectTypeOf<WidgetRenderProps<P>['props']>().toEqualTypeOf<P>();
    expectTypeOf<WidgetRenderProps<P>['size']>().toEqualTypeOf<{ width: number; height: number }>();
    expectTypeOf<WidgetRenderProps<P>['mode']>().toEqualTypeOf<'edit' | 'view'>();
    expectTypeOf<WidgetRenderProps<P>['emit']>().parameters.toEqualTypeOf<[event: string, payload?: unknown]>();
  });

  it('os dados distinguem carregando, vazio, pronto, erro e sem dataset', () => {
    expectTypeOf<WidgetData['status']>().toEqualTypeOf<'loading' | 'empty' | 'ready' | 'error' | 'none'>();
    expectTypeOf<Extract<WidgetData, { status: 'ready' }>['rows']>().toEqualTypeOf<readonly Readonly<Record<string, unknown>>[]>();
    expectTypeOf<Extract<WidgetData, { status: 'error' }>['error']>().toEqualTypeOf<{ code: string; message: string }>();
  });

  it('papéis de dados e formulário são declarativos', () => {
    expectTypeOf<DataContract['roles'][number]['type']>().toEqualTypeOf<'dimension' | 'measure' | 'time'>();
    expectTypeOf<ConfigSchema['tabs'][number]['fields'][number]['path']>().toEqualTypeOf<string>();
  });

  it('texto de widget: chave de mensagem ou textos por idioma', () => {
    const es = createTranslator('es-AR');
    expect(resolveText('widget.vazio', es)).toBe('No hay datos para mostrar.');
    expect(resolveText({ 'pt-BR': 'Rota', es: 'Ruta' }, es)).toBe('Ruta');
    expect(resolveText({ 'en-US': 'Route' }, es)).toBe('Route');
  });
});
