// Configuração do painel (tarefa 4.4; RFC-003, seções 2 e 6): aparece no painel direito quando nada está
// selecionado. Esquema, paleta (embutidas e do tenant), fundo, espaçamento e atualização automática,
// com o mínimo do tenant (`data.min-refresh`). Toda alteração é comando.
import { useEffect, useState } from 'react';
import { Button, ColorInput, Group, NumberInput, Select, Stack, Text, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard } from '../modelo';
import { BUILTIN_PALETTES } from '../tema/paletas';
import { setLayout, setRefresh, setTheme } from './comandos';
import { parseDuration } from './salvamento';
import type { EditorStore } from './store';
import { canvasParaGrade, converterModo, gradeParaCanvas } from './canvas/conversao';
import { canvasPresets } from '../telas/ListaDePaineis';
import type { EditorSettings } from '../api/tipos';

interface Props { store: EditorStore; doc: Dashboard; settings: EditorSettings; chrome: ThemeTokens }

export function PainelDoPainel({ store, doc, settings, chrome }: Props) {
  const { i18n, palettes } = useArchBoard();
  const t = i18n.t;
  const theme = doc.theme ?? {};
  // Paletas: as embutidas, as que o tenant oferece (`theme.palettes`) e as que o hospedeiro informa.
  const tenant = Array.isArray(settings['theme.palettes']) ? (settings['theme.palettes'] as unknown[]).map(String) : [];
  const paletteIds = [...new Set([...Object.keys(BUILTIN_PALETTES), ...tenant, ...Object.keys(palettes)])];
  const paletteLabel = (id: string) => (i18n.has(`editor.paleta.${id}`) ? t(`editor.paleta.${id}`) : id);
  const minSeconds = Math.ceil(parseDuration(settings['data.min-refresh'], 30_000) / 1000);
  const interval = doc.refresh?.intervalSeconds;
  const [refresh, setRefreshDraft] = useState<number | ''>(interval ?? '');
  useEffect(() => setRefreshDraft(interval ?? ''), [interval]);
  const refreshError = refresh !== '' && refresh < minSeconds ? t('editor.painel.atualizacao-minima', { n: minSeconds }) : null;
  const columns = typeof doc.layout?.columns === 'number' ? doc.layout.columns : 24;

  return (
    <Stack gap="xs" p="xs" data-testid="dashboard-settings">
      <Title order={6}>{t('editor.painel.titulo')}</Title>
      <ModoDoPainel store={store} doc={doc} settings={settings} chrome={chrome} columns={columns} />
      <Select size="xs" label={t('editor.painel.esquema')} allowDeselect={false} value={theme.scheme ?? 'inherit'}
        data={[{ value: 'inherit', label: t('editor.painel.esquema.inherit') }, { value: 'light', label: t('editor.tema.claro') }, { value: 'dark', label: t('editor.tema.escuro') }]}
        onChange={(v) => v && store.execute(setTheme({ scheme: v as 'light' | 'dark' | 'inherit' }))} />
      <Select size="xs" label={t('editor.painel.paleta')} allowDeselect={false} value={typeof theme.palette === 'string' ? theme.palette : 'default'}
        data={paletteIds.map((id) => ({ value: id, label: paletteLabel(id) }))}
        onChange={(v) => v && store.execute(setTheme({ palette: v }))} />
      <ColorInput size="xs" format="hex" label={t('editor.painel.fundo')} value={typeof theme.background === 'string' ? theme.background : ''}
        eyeDropperButtonProps={{ 'aria-label': t('editor.estilo.conta-gotas') }}
        onChangeEnd={(v) => store.execute(setTheme({ background: v || undefined }))} />
      <NumberInput size="xs" min={0} max={200} label={t('editor.painel.espacamento')} value={typeof doc.layout?.gap === 'number' ? doc.layout.gap : ''}
        onChange={(v) => typeof v === 'number' && store.execute(setLayout({ gap: v }))} />
      <NumberInput size="xs" min={minSeconds} label={t('editor.painel.atualizacao')} description={t('editor.painel.atualizacao-dica', { n: minSeconds })}
        value={refresh} error={refreshError || undefined}
        onChange={(v) => setRefreshDraft(typeof v === 'number' ? v : '')}
        onBlur={() => {
          if (refreshError) return;
          const next = refresh === '' || refresh === 0 ? undefined : refresh;
          if (next !== interval) store.execute(setRefresh(next));
        }} />
      <Text size="sm" style={{ color: chrome.dimmed }}>{t('editor.direito.selecione')}</Text>
    </Stack>
  );
}

/**
 * Modo do painel (ADR-004): na grade, as colunas; no canvas, o tamanho e o ajuste da tela. A conversão entre
 * modos é ação explícita, num passo de desfazer (spec canvas-layout, "Conversão explícita entre modos").
 */
function ModoDoPainel({ store, doc, settings, chrome, columns }: { store: EditorStore; doc: Dashboard; settings: EditorSettings; chrome: ThemeTokens; columns: number }) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const presets = canvasPresets(settings);
  const [destino, setDestino] = useState(presets[0]?.value ?? '1920x1080');
  const [confirmar, setConfirmar] = useState(false);
  const liberados = Array.isArray(settings['layout.modes-enabled']) ? (settings['layout.modes-enabled'] as unknown[]).map(String) : ['grid', 'canvas'];
  if (doc.layout?.mode !== 'canvas') {
    return (
      <Stack gap={4} data-testid="dashboard-mode">
        <Text size="xs" style={{ color: chrome.dimmed }}>{t('editor.painel.modo-grade', { n: columns })}</Text>
        {liberados.includes('canvas') && (
          <Group gap={4} align="flex-end" wrap="nowrap">
            <Select size="xs" style={{ flex: 1 }} label={t('editor.painel.converter-para-canvas')} allowDeselect={false} value={destino}
              data={presets.map((p) => ({ value: p.value, label: `${p.width} × ${p.height}` }))} onChange={(v) => v && setDestino(v)} />
            <Button size="xs" variant="default" data-testid="convert-to-canvas" onClick={() => {
              const tela = presets.find((p) => p.value === destino) ?? { width: 1920, height: 1080 };
              store.execute(converterModo((d) => gradeParaCanvas(d, tela)));
              store.select([]);
            }}>{t('editor.painel.converter')}</Button>
          </Group>
        )}
      </Stack>
    );
  }
  const num = (v: unknown, padrao: number) => (typeof v === 'number' ? v : padrao);
  return (
    <Stack gap={4} data-testid="dashboard-mode">
      <Text size="xs" style={{ color: chrome.dimmed }}>{t('editor.painel.modo-canvas')}</Text>
      <Group gap={4} grow>
        <NumberInput size="xs" min={100} max={16000} label={t('editor.painel.largura')} value={doc.layout.width ?? 1920}
          onChange={(v) => typeof v === 'number' && v >= 100 && store.execute(setLayout({ width: v }))} />
        <NumberInput size="xs" min={100} max={16000} label={t('editor.painel.altura')} value={doc.layout.height ?? 1080}
          onChange={(v) => typeof v === 'number' && v >= 100 && store.execute(setLayout({ height: v }))} />
      </Group>
      <Select size="xs" label={t('editor.painel.ajuste')} allowDeselect={false} value={String(doc.layout.fit ?? 'contain')}
        data={['contain', 'cover', 'stretch'].map((f) => ({ value: f, label: t(`editor.painel.ajuste.${f}`) }))}
        onChange={(v) => v && store.execute(setLayout({ fit: v as 'contain' }))} />
      {liberados.includes('grid') && (confirmar
        ? <Stack gap={4}>
            <Text size="xs">{t('editor.painel.converter-aviso')}</Text>
            <Group gap={4}>
              <Button size="compact-xs" color="red.9" data-testid="confirm-convert-to-grid" onClick={() => {
                store.execute(converterModo((d) => canvasParaGrade(d, {
                  columns: num(settings['layout.grid.columns'], 24), rowHeight: num(settings['layout.grid.row-height'], 16), gap: num(settings['layout.grid.gap'], 8),
                })));
                store.select([]);
                setConfirmar(false);
              }}>{t('editor.painel.converter-para-grade')}</Button>
              <Button size="compact-xs" variant="default" onClick={() => setConfirmar(false)}>{t('editor.cancelar')}</Button>
            </Group>
          </Stack>
        : <Button size="xs" variant="default" data-testid="convert-to-grid" onClick={() => setConfirmar(true)}>{t('editor.painel.converter-para-grade')}</Button>)}
    </Stack>
  );
}
