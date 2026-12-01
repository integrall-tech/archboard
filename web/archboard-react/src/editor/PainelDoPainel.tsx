// Configuração do painel (tarefa 4.4; RFC-003, seções 2 e 6): aparece no painel direito quando nada está
// selecionado. Esquema, paleta (embutidas e do tenant), fundo, espaçamento e atualização automática,
// com o mínimo do tenant (`data.min-refresh`). Toda alteração é comando.
import { useEffect, useState } from 'react';
import { ColorInput, NumberInput, Select, Stack, Text, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard } from '../modelo';
import { BUILTIN_PALETTES } from '../tema/paletas';
import { setLayout, setRefresh, setTheme } from './comandos';
import { parseDuration } from './salvamento';
import type { EditorStore } from './store';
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
      <Text size="xs" style={{ color: chrome.dimmed }}>{t('editor.painel.modo-grade', { n: columns })}</Text>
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
