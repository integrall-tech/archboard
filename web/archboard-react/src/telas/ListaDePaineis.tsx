// Lista de painéis (tarefa 7.1; contrato de telas, `dashboards-list`): busca, modo, estado, destino,
// alteração e autor, com abrir, duplicar e excluir. "Novo painel" cria o rascunho com a grade do tenant
// (`layout.grid.*`) e só nos modos liberados (`layout.modes-enabled`) que este editor sabe editar. "Agendar envio"
// (ADR-031) abre a gaveta das agendas de um painel publicado, com a agenda disponível no tenant (`schedule.enabled`).
import { useCallback, useEffect, useMemo, useState } from 'react';
import { ActionIcon, Badge, Button, Center, Drawer, Group, Loader, Menu, Radio, Select, Stack, Table, Text, TextInput, Title, UnstyledButton, VisuallyHidden } from '@mantine/core';
import { Dialogo } from './Dialogo';
import { DashboardSchedules } from './AgendasDoPainel';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { DashboardSummary, EditorSettings } from '../api/tipos';
import type { Dashboard } from '../modelo';
import { targetText } from '../editor/Historico';
import { useStrongColor } from '../editor/cores';
import { useChrome } from './useChrome';

export interface DashboardListProps {
  /** Abrir um painel (no editor do hospedeiro). Também chamado depois de criar ou duplicar. */
  onOpen: (dashboardId: string) => void;
  /** Abrir a galeria de templates (no hospedeiro); sem ela, o botão não aparece. */
  onTemplates?: () => void;
}

/** Modos que o editor deste pacote edita: grade e canvas livre (ADR-004). */
export const EDITABLE_MODES = ['grid', 'canvas'] as const;

type Load = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; list: DashboardSummary[]; settings: EditorSettings };

const num = (v: unknown, fallback: number) => (typeof v === 'number' && Number.isFinite(v) ? v : fallback);

/** Documento de um painel novo em grade, com os padrões do tenant (RFC-005, "Editor e layout"). */
export function newGridDashboard(name: string, settings: EditorSettings): Dashboard {
  const layout: Dashboard['layout'] = {
    mode: 'grid',
    columns: num(settings['layout.grid.columns'], 24),
    rowHeight: num(settings['layout.grid.row-height'], 16),
    gap: num(settings['layout.grid.gap'], 8),
  };
  const bp = settings['layout.grid.breakpoints'];
  if (bp && typeof bp === 'object' && !Array.isArray(bp)) layout.breakpoints = bp as NonNullable<Dashboard['layout']['breakpoints']>;
  return { schemaVersion: 1, name, layout, widgets: [] } as Dashboard;
}

/** Tamanhos de tela oferecidos (`layout.canvas.presets`, RFC-005), como "1920x1080". */
export function canvasPresets(settings: EditorSettings): { width: number; height: number; value: string }[] {
  const lista = Array.isArray(settings['layout.canvas.presets']) ? (settings['layout.canvas.presets'] as unknown[]).map(String) : ['1920x1080', '3840x2160', '1080x1920'];
  return lista.map((v) => /^(\d+)x(\d+)$/.exec(v.trim())).filter((m): m is RegExpExecArray => !!m)
    .map((m) => ({ width: Number(m[1]), height: Number(m[2]), value: `${m[1]}x${m[2]}` }));
}

/** Documento de um painel novo em canvas livre: tela do tamanho escolhido, esquema escuro e paleta de telão. */
export function newCanvasDashboard(name: string, tela: { width: number; height: number }): Dashboard {
  return {
    schemaVersion: 1, name,
    layout: { mode: 'canvas', width: tela.width, height: tela.height, fit: 'contain' },
    theme: { scheme: 'dark', palette: 'display' },
    widgets: [],
  } as Dashboard;
}

export function DashboardList({ onOpen, onTemplates }: DashboardListProps) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const strong = useStrongColor();
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [query, setQuery] = useState('');
  const [creating, setCreating] = useState(false);
  const [confirm, setConfirm] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [agendas, setAgendas] = useState<DashboardSummary | null>(null);

  const reload = useCallback(async (signal?: AbortSignal) => {
    try {
      const [list, settings] = await Promise.all([api.listDashboards({ signal }), api.getEditorSettings({ signal })]);
      if (!signal?.aborted) setLoad({ status: 'ready', list, settings });
    } catch (e) {
      if (!signal?.aborted) setLoad({ status: 'error', error: e });
    }
  }, [api]);
  useEffect(() => {
    const c = new AbortController();
    void reload(c.signal);
    return () => c.abort();
  }, [reload]);

  const agendar = load.status === 'ready' && load.settings['schedule.enabled'] === true;
  const rows = useMemo(() => {
    if (load.status !== 'ready') return [];
    const q = query.trim().toLocaleLowerCase(i18n.locale);
    return [...load.list]
      .filter((d) => !q || d.name.toLocaleLowerCase(i18n.locale).includes(q) || d.updatedBy.toLocaleLowerCase(i18n.locale).includes(q))
      .sort((a, b) => b.updatedAt.localeCompare(a.updatedAt));
  }, [load, query, i18n.locale]);

  const act = async (action: () => Promise<void>) => {
    setError(null);
    try { await action(); } catch (e) { setError(e); }
  };
  const date = (iso: string) => new Date(iso).toLocaleString(i18n.locale, { dateStyle: 'short', timeStyle: 'short' });
  const mode = (m: string | null) => (m && i18n.has(`telas.paineis.modo.${m}`) ? t(`telas.paineis.modo.${m}`) : (m ?? '—'));

  let body;
  if (load.status === 'loading') body = <Center p="xl"><Loader aria-label={t('telas.carregando')} /></Center>;
  else if (load.status === 'error') {
    body = <Stack align="center" p="xl" role="alert"><Text size="sm">{problemMessage(load.error, t)}</Text>
      <Button size="xs" variant="default" onClick={() => { setLoad({ status: 'loading' }); void reload(); }}>{t('widget.tentar-de-novo')}</Button></Stack>;
  } else {
    body = (
      <Table data-testid="dashboards-table" highlightOnHover verticalSpacing="xs">
        <Table.Thead>
          <Table.Tr>
            {['nome', 'modo', 'estado', 'destino', 'alterado', 'autor'].map((c) => <Table.Th key={c}>{t(`telas.paineis.coluna.${c}`)}</Table.Th>)}
            <Table.Th><VisuallyHidden>{t('telas.acoes')}</VisuallyHidden></Table.Th>
          </Table.Tr>
        </Table.Thead>
        <Table.Tbody>
          {rows.length === 0 && <Table.Tr><Table.Td colSpan={7}><Text size="sm" style={{ color: chrome.dimmed }}>
            {query ? t('telas.paineis.nada-encontrado') : t('telas.paineis.vazio')}</Text></Table.Td></Table.Tr>}
          {rows.map((d) => (
            <Table.Tr key={d.id} data-dashboard={d.id}>
              <Table.Td>
                <UnstyledButton fw={600} style={{ color: chrome.text, textDecoration: 'underline', textUnderlineOffset: 3 }} onClick={() => onOpen(d.id)}>{d.name}</UnstyledButton>
              </Table.Td>
              <Table.Td>{mode(d.layoutMode)}</Table.Td>
              <Table.Td>
                <Badge tt="none" variant="default" styles={{ root: { background: chrome.hover, color: d.activeReleaseId ? chrome.positive : chrome.text } }}>
                  {!d.activeReleaseId ? t('telas.paineis.rascunho')
                    : typeof d.activeReleaseNumber === 'number' ? t('telas.paineis.publicado-n', { n: d.activeReleaseNumber }) : t('telas.paineis.publicado')}
                </Badge>
              </Table.Td>
              <Table.Td>{d.targets.length === 0 ? '—' : d.targets.map((x) => targetText(x, t('editor.publicar.qualquer'))).join('; ')}</Table.Td>
              <Table.Td style={{ fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap' }}>{date(d.updatedAt)}</Table.Td>
              <Table.Td>{d.updatedBy}</Table.Td>
              <Table.Td>
                {confirm === d.id
                  ? <Group gap={4} wrap="nowrap">
                      <Button size="compact-xs" color="red.9" onClick={() => void act(async () => { await api.deleteDashboard(d.id); setConfirm(null); await reload(); })}>
                        {t('telas.paineis.confirmar-exclusao')}
                      </Button>
                      <Button size="compact-xs" variant="default" onClick={() => setConfirm(null)}>{t('editor.cancelar')}</Button>
                    </Group>
                  : <Group gap={4} wrap="nowrap" justify="flex-end">
                    {agendar && d.activeReleaseId && (
                      <Button size="compact-xs" variant="default" data-testid="open-schedules" onClick={() => setAgendas(d)}>{t('telas.paineis.agendar')}</Button>
                    )}
                    <Menu position="bottom-end" withinPortal>
                      <Menu.Target>
                        <ActionIcon variant="subtle" aria-label={t('telas.paineis.acoes-de', { name: d.name })}><span aria-hidden>⋯</span></ActionIcon>
                      </Menu.Target>
                      <Menu.Dropdown>
                        <Menu.Item onClick={() => onOpen(d.id)}>{t('telas.paineis.abrir')}</Menu.Item>
                        <Menu.Item onClick={() => void act(async () => {
                          const copy = await api.duplicateDashboard(d.id, t('telas.paineis.nome-copia', { name: d.name }));
                          onOpen(copy.id);
                        })}>{t('telas.paineis.duplicar')}</Menu.Item>
                        <Menu.Item color="red.9" onClick={() => setConfirm(d.id)}>{t('telas.paineis.excluir')}</Menu.Item>
                      </Menu.Dropdown>
                    </Menu>
                    </Group>}
              </Table.Td>
            </Table.Tr>
          ))}
        </Table.Tbody>
      </Table>
    );
  }

  return (
    <Stack data-screen="dashboards-list" data-state={load.status} gap="sm" p="md"
      style={{ ['--mantine-color-dimmed' as string]: chrome.dimmed }}>
      <Title order={2}>{t('telas.paineis.titulo')}</Title>
      <Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.paineis.lead')}</Text>
      <Group justify="space-between">
        <TextInput size="xs" w={280} type="search" aria-label={t('telas.paineis.buscar')} placeholder={t('telas.paineis.buscar')}
          value={query} onChange={(e) => setQuery(e.currentTarget.value)} />
        <Group gap="xs">
          {onTemplates && <Button size="xs" variant="default" data-testid="open-templates" onClick={onTemplates}>{t('telas.paineis.templates')}</Button>}
          <Button size="xs" color={strong} autoContrast data-testid="new-dashboard" disabled={load.status !== 'ready'} onClick={() => setCreating(true)}>
            {t('telas.paineis.novo')}
          </Button>
        </Group>
      </Group>
      {error !== null && <Text size="sm" role="alert">{problemMessage(error, t)}</Text>}
      <div style={{ overflowX: 'auto', border: `1px solid ${chrome.border}`, borderRadius: 8 }}>{body}</div>
      <Drawer opened={agendas !== null} onClose={() => setAgendas(null)} position="right" size="xl" data-testid="schedules-drawer"
        title={agendas ? t('agenda.titulo', { name: agendas.name }) : ''}>
        {agendas && <DashboardSchedules dashboardId={agendas.id} />}
      </Drawer>
      {load.status === 'ready' && (
        <NovoPainel opened={creating} onClose={() => setCreating(false)} settings={load.settings}
          onCreate={async (name, mode, tela) => {
            const doc = mode === 'canvas' && tela ? newCanvasDashboard(name, tela) : newGridDashboard(name, load.settings);
            const d = await api.createDashboard(doc);
            onOpen(d.id);
          }} />
      )}
    </Stack>
  );
}

function NovoPainel({ opened, onClose, settings, onCreate }: {
  opened: boolean; onClose: () => void; settings: EditorSettings;
  onCreate: (name: string, mode: string, tela?: { width: number; height: number }) => Promise<void>;
}) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const chrome = useChrome();
  const enabled = Array.isArray(settings['layout.modes-enabled']) ? (settings['layout.modes-enabled'] as unknown[]).map(String) : ['grid'];
  const modes = enabled.filter((m) => (EDITABLE_MODES as readonly string[]).includes(m));
  const [name, setName] = useState('');
  const [mode, setMode] = useState<string>(modes[0] ?? '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const presets = canvasPresets(settings);
  const [preset, setPreset] = useState(presets[0]?.value ?? '');
  // Ao abrir: nome padrão e o primeiro modo editável.
  const first = modes[0] ?? '';
  const untitled = t('telas.paineis.sem-titulo');
  useEffect(() => { if (opened) { setName(untitled); setError(null); setMode(first); } }, [opened, untitled, first]);

  return (
    <Dialogo opened={opened} onClose={onClose} title={t('telas.paineis.novo')}>
      <Stack gap="sm" data-testid="new-dialog">
        <TextInput label={t('telas.paineis.nome')} value={name} onChange={(e) => setName(e.currentTarget.value)} data-autofocus />
        <Radio.Group label={t('telas.paineis.modo')} value={mode} onChange={setMode}>
          <Stack gap={6} mt={4}>
            {enabled.map((m) => (
              <Radio key={m} value={m} disabled={!modes.includes(m)} label={t(`telas.paineis.modo-descricao.${m}`)}
                description={modes.includes(m) ? undefined : t('telas.paineis.modo-indisponivel')} />
            ))}
          </Stack>
        </Radio.Group>
        {mode === 'canvas' && (
          <Select label={t('telas.paineis.tamanho-tela')} allowDeselect={false} value={preset} onChange={(v) => v && setPreset(v)}
            data={presets.map((p) => ({ value: p.value, label: t('telas.paineis.tamanho-valor', { w: p.width, h: p.height }) }))} />
        )}
        {modes.length === 0 && <Text size="sm" role="alert">{t('telas.paineis.sem-modo')}</Text>}
        {error !== null && <Text size="sm" role="alert">{problemMessage(error, t)}</Text>}
        <Group justify="flex-end">
          <Button size="xs" variant="default" onClick={onClose}>{t('editor.cancelar')}</Button>
          <Button size="xs" color={strong} autoContrast loading={busy} disabled={!name.trim() || !mode}
            onClick={async () => {
              setBusy(true);
              setError(null);
              const tela = presets.find((p) => p.value === preset);
              try { await onCreate(name.trim(), mode, tela); onClose(); } catch (e) { setError(e); } finally { setBusy(false); }
            }}>
            {t('telas.paineis.criar')}
          </Button>
        </Group>
      </Stack>
    </Dialogo>
  );
}
