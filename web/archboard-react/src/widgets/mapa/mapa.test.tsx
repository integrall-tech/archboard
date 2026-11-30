import { describe, expect, it } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../../provider/ArchBoardProvider';
import { TEMA } from '../../../test/apoio';
import { builtinWidgets } from '../../registro/catalogo';
import { WidgetFrame } from '../../widget/WidgetFrame';
import type { WidgetData } from '../../contrato/widget';
import type { DashboardWidget } from '../../modelo';
import { mapRegions, mix } from './Choropleth';
import { regionCode, UFS } from './uf';
import brUf from './br-uf.json';

type Pronto = Extract<WidgetData, { status: 'ready' }>;
const pronto = (rows: Record<string, unknown>[]): Pronto => ({ status: 'ready', fields: Object.keys(rows[0] ?? {}).map((f) => ({ field: f })), rows, updatedAt: 't' });
const w = (props: Record<string, unknown>): DashboardWidget => ({ id: 'mapa', type: 'choropleth-br', typeVersion: 1, placement: {}, props, data: { dataset: 'd', mapping: { region: 'uf', value: 'total' } } });
const exibir = async (props: Record<string, unknown>, data: WidgetData, geojson?: Record<string, object>) => {
  render(
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api" widgets={builtinWidgets} geojson={geojson}>
        <WidgetFrame widget={w(props)} data={data} theme={TEMA} />
      </ArchBoardProvider>
    </MantineProvider>,
  );
  await act(async () => { await new Promise((r) => setTimeout(r, 0)); });
};
const quadrado = (codarea: string, x: number) => ({ type: 'Feature', properties: { codarea },
  geometry: { type: 'Polygon', coordinates: [[[x, 0], [x + 1, 0], [x + 1, 1], [x, 1], [x, 0]]] } });

describe('recorte de UF embutido (ADR-021)', () => {
  it('tem as 27 UFs do IBGE, casadas por codarea', () => {
    expect(brUf.features.map((f) => f.properties.codarea).sort()).toEqual(UFS.map((u) => u.code).sort());
  });

  it('sigla e código de UF viram código; município exige 7 dígitos', () => {
    expect(regionCode('pr', 'uf')).toBe('41');
    expect(regionCode(41, 'uf')).toBe('41');
    expect(regionCode('XX', 'uf')).toBeNull();
    expect(regionCode('4115200', 'municipio')).toBe('4115200');
    expect(regionCode('PR', 'municipio')).toBeNull();
  });

  it('soma valores da mesma região e ignora as desconhecidas', () => {
    expect(mapRegions([{ uf: 'PR', v: 1 }, { uf: '41', v: 2 }, { uf: 'XX', v: 9 }, { uf: 'SP', v: 'a' }], 'uf', 'v', 'uf'))
      .toEqual([{ code: '41', source: 'PR', value: 3 }]);
  });

  it('desenha o mapa de UF com resumo acessível e o crédito ao IBGE', async () => {
    await exibir({ title: 'Vendas por UF', format: 'integer' }, pronto([{ uf: 'PR', total: 1200 }, { uf: 'SC', total: 300 }, { uf: 'SP', total: 800 }]));
    const img = screen.getByRole('img');
    expect(img.getAttribute('aria-label')).toBe('Vendas por UF: 3 itens; maior valor 1.200, menor 300.');
    expect(img.querySelectorAll('path').length).toBeGreaterThan(27);
    expect(screen.getByTestId('mapa').textContent).toContain('Fonte: IBGE');
  });
});

describe('municípios', () => {
  it('sem o recorte no provider, mostra o aviso', async () => {
    await exibir({ level: 'municipio' }, pronto([{ uf: '4115200', total: 1 }]));
    expect(screen.queryByRole('img')).toBeNull();
    expect(screen.getByTestId('mapa').textContent).toContain('O recorte de municípios não foi informado pela aplicação.');
  });

  it('com o recorte br-municipios do provider, desenha os municípios', async () => {
    const geo = { type: 'FeatureCollection', features: [quadrado('4115200', 0), quadrado('4113700', 2)] };
    await exibir({ level: 'municipio' }, pronto([{ uf: '4115200', total: 5 }, { uf: '4113700', total: 7 }]), { 'br-municipios': geo });
    expect(screen.getByRole('img').getAttribute('aria-label')).toMatch(/: 2 itens;/);
  });
});

describe('mix', () => {
  it('mistura duas cores', () => {
    expect(mix('#ffffff', '#000000', 0.5)).toBe('#808080');
    expect(mix('#fff', '#1d6fb8', 1)).toBe('#1d6fb8');
  });
});
