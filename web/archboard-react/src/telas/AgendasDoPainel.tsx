// Envio agendado de um painel (ADR-031; add-scheduled-delivery, tarefa 7.2): as agendas, o formulário de criação e
// alteração e o histórico de envios, como no protótipo (gaveta `schedules-drawer`). Quem decide se pode agendar é o
// servidor: sem a ação SCHEDULE, as rotas respondem 403.
import { useCallback, useEffect, useMemo, useState } from 'react';
import { Alert, Badge, Button, Checkbox, Group, Select, Stack, Table, Text, TextInput, Title } from '@mantine/core';
import { problemMessage } from '../api/cliente';
import type { DeliveryInfo, ScheduleInfo, ScheduleOptions, ScheduleRequest } from '../api/tipos';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { useChrome } from './useChrome';

export interface DashboardSchedulesProps {
  /** Painel das agendas; o envio leva a publicação vigente dele. */
  dashboardId: string;
}

const DIAS = ['monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday'] as const;

type Load = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; options: ScheduleOptions; list: ScheduleInfo[] };

/** Formulário vazio: semanal, segunda, 07:00, o primeiro formato e canal liberados, sem grupo. */
export function formularioVazio(options: ScheduleOptions): ScheduleRequest {
  return { frequency: 'weekly', dayOfWeek: 'monday', dayOfMonth: null, time: '07:00',
    format: (options.formats.includes('pdf') ? 'pdf' : options.formats[0] ?? 'png') as ScheduleRequest['format'],
    groups: [], channel: options.channels[0]?.key ?? '' };
}

function doFormulario(s: ScheduleInfo): ScheduleRequest {
  return { frequency: s.frequency, dayOfWeek: s.dayOfWeek, dayOfMonth: s.dayOfMonth, time: s.time, format: s.format,
    groups: [...s.groups], channel: s.channel };
}

/** Só os campos da frequência escolhida vão ao servidor. */
function paraEnviar(f: ScheduleRequest): ScheduleRequest {
  return { ...f, dayOfWeek: f.frequency === 'weekly' ? f.dayOfWeek : null, dayOfMonth: f.frequency === 'monthly' ? f.dayOfMonth : null };
}

export function DashboardSchedules({ dashboardId }: DashboardSchedulesProps) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [form, setForm] = useState<ScheduleRequest | null>(null);
  const [editando, setEditando] = useState<string | null>(null);
  const [selecionada, setSelecionada] = useState<string | null>(null);
  const [historico, setHistorico] = useState<DeliveryInfo[] | null>(null);
  const [erro, setErro] = useState<unknown>(null);
  const [salvando, setSalvando] = useState(false);
  const [excluir, setExcluir] = useState<string | null>(null);

  const carregar = useCallback(async (signal?: AbortSignal) => {
    try {
      const [options, list] = await Promise.all([api.getScheduleOptions({ signal }), api.listSchedules(dashboardId, { signal })]);
      if (signal?.aborted) return;
      setLoad({ status: 'ready', options, list });
      setForm((f) => f ?? formularioVazio(options));
      setSelecionada((s) => (s && list.some((x) => x.id === s) ? s : list[0]?.id ?? null));
    } catch (error) {
      if (!signal?.aborted) setLoad({ status: 'error', error });
    }
  }, [api, dashboardId]);

  useEffect(() => {
    const c = new AbortController();
    void carregar(c.signal);
    return () => c.abort();
  }, [carregar]);

  useEffect(() => {
    if (!selecionada) { setHistorico(null); return undefined; }
    const c = new AbortController();
    api.listDeliveries(selecionada, { signal: c.signal }).then((h) => { if (!c.signal.aborted) setHistorico(h); },
      (error: unknown) => { if (!c.signal.aborted) setErro(error); });
    return () => c.abort();
  }, [api, selecionada, load]);

  const fuso = load.status === 'ready' ? load.options.timezone : undefined;
  const dataHora = useMemo(() => new Intl.DateTimeFormat(i18n.locale, { dateStyle: 'short', timeStyle: 'short', timeZone: fuso }), [i18n.locale, fuso]);
  const nomeDoDia = useMemo(() => {
    const f = new Intl.DateTimeFormat(i18n.locale, { weekday: 'long', timeZone: 'UTC' });
    // 2024-01-01 foi segunda-feira.
    return Object.fromEntries(DIAS.map((d, i) => [d, f.format(new Date(Date.UTC(2024, 0, 1 + i)))])) as Record<string, string>;
  }, [i18n.locale]);

  if (load.status === 'loading') return <Text size="sm" style={{ color: chrome.dimmed }}>{t('agenda.carregando')}</Text>;
  if (load.status === 'error') return <Alert color="red" role="alert">{problemMessage(load.error, t)}</Alert>;
  const { options, list } = load;
  const grupo = (id: string | null) => (id ? options.groups.find((g) => g.id === id)?.name ?? id : '—');
  const canal = (k: string) => options.channels.find((c) => c.key === k)?.name ?? k;
  const formato = (f: string) => t(`agenda.formato.${f}`);
  const quando = (s: ScheduleInfo | ScheduleRequest) => {
    const base = t(`agenda.frequencia.${s.frequency}`);
    const dia = s.frequency === 'weekly' && s.dayOfWeek ? ` · ${nomeDoDia[s.dayOfWeek] ?? s.dayOfWeek}`
      : s.frequency === 'monthly' ? ` · ${s.dayOfMonth === 0 ? t('agenda.ultimo-dia') : t('agenda.dia-n', { n: s.dayOfMonth ?? 1 })}` : '';
    return `${base}${dia} · ${s.time}`;
  };

  const agir = async (fn: () => Promise<unknown>) => {
    setErro(null);
    try { await fn(); await carregar(); } catch (error) { setErro(error); }
  };
  const salvar = async () => {
    if (!form) return;
    setSalvando(true);
    await agir(async () => {
      const salva = editando ? await api.updateSchedule(editando, paraEnviar(form)) : await api.createSchedule(dashboardId, paraEnviar(form));
      setSelecionada(salva.id);
      setEditando(null);
      setForm(formularioVazio(options));
    });
    setSalvando(false);
  };
  const f = form ?? formularioVazio(options);
  const set = (patch: Partial<ScheduleRequest>) => setForm({ ...f, ...patch });

  return (
    <Stack gap="md" data-testid="schedules">
      {erro !== null && <Alert color="red" role="alert" withCloseButton onClose={() => setErro(null)}>{problemMessage(erro, t)}</Alert>}
      <div style={{ overflowX: 'auto', border: `1px solid ${chrome.border}`, borderRadius: 8 }}>
        <Table data-testid="schedules-table" verticalSpacing="xs" highlightOnHover>
          <Table.Thead><Table.Tr>
            {['quando', 'formato', 'grupos', 'canal', 'estado', 'proximo'].map((c) => <Table.Th key={c}>{t(`agenda.coluna.${c}`)}</Table.Th>)}
            <Table.Th>{t('telas.acoes')}</Table.Th>
          </Table.Tr></Table.Thead>
          <Table.Tbody>
            {list.length === 0 && <Table.Tr><Table.Td colSpan={7}><Text size="sm" style={{ color: chrome.dimmed }}>{t('agenda.vazio')}</Text></Table.Td></Table.Tr>}
            {list.map((s) => (
              <Table.Tr key={s.id} data-schedule={s.id} data-selected={s.id === selecionada || undefined}
                style={{ cursor: 'pointer', background: s.id === selecionada ? chrome.hover : undefined }} onClick={() => setSelecionada(s.id)}>
                <Table.Td>{quando(s)}</Table.Td>
                <Table.Td>{formato(s.format)}</Table.Td>
                <Table.Td>{s.groups.map(grupo).join(', ')}</Table.Td>
                <Table.Td>{canal(s.channel)}</Table.Td>
                <Table.Td><Badge tt="none" variant="default" styles={{ root: { background: chrome.hover, color: s.active ? chrome.positive : chrome.text } }}>
                  {t(s.active ? 'agenda.ativa' : 'agenda.pausada')}</Badge></Table.Td>
                <Table.Td style={{ fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap' }}>{s.nextRunAt ? dataHora.format(new Date(s.nextRunAt)) : '—'}</Table.Td>
                <Table.Td onClick={(e) => e.stopPropagation()}>
                  <Group gap={4} wrap="nowrap">
                    <Button size="compact-xs" variant="default" onClick={() => { setEditando(s.id); setForm(doFormulario(s)); }}>{t('agenda.alterar')}</Button>
                    <Button size="compact-xs" variant="default"
                      onClick={() => void agir(() => (s.active ? api.pauseSchedule(s.id) : api.resumeSchedule(s.id)))}>
                      {t(s.active ? 'agenda.pausar' : 'agenda.retomar')}</Button>
                    {excluir === s.id
                      ? <Button size="compact-xs" color="red.9" onClick={() => void agir(async () => { await api.deleteSchedule(s.id); setExcluir(null); })}>
                          {t('agenda.confirmar-exclusao')}</Button>
                      : <Button size="compact-xs" variant="subtle" color="red.9" onClick={() => setExcluir(s.id)}>{t('agenda.excluir')}</Button>}
                  </Group>
                </Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </div>

      <form data-testid="schedule-form" onSubmit={(e) => { e.preventDefault(); void salvar(); }}>
        <Stack gap="xs">
          <Title order={4}>{t(editando ? 'agenda.alterar-agenda' : 'agenda.nova')}</Title>
          <Group grow align="flex-start">
            <Select label={t('agenda.campo.frequencia')} allowDeselect={false} value={f.frequency}
              data={(['daily', 'weekly', 'monthly'] as const).map((v) => ({ value: v, label: t(`agenda.frequencia.${v}`) }))}
              onChange={(v) => set({ frequency: (v ?? 'weekly') as ScheduleRequest['frequency'],
                dayOfWeek: f.dayOfWeek ?? 'monday', dayOfMonth: f.dayOfMonth ?? 1 })} />
            {f.frequency === 'weekly' && (
              <Select label={t('agenda.campo.dia')} allowDeselect={false} value={f.dayOfWeek ?? 'monday'}
                data={DIAS.map((d) => ({ value: d, label: nomeDoDia[d] ?? d }))} onChange={(v) => set({ dayOfWeek: v })} />
            )}
            {f.frequency === 'monthly' && (
              <Select label={t('agenda.campo.dia')} allowDeselect={false} value={String(f.dayOfMonth ?? 1)}
                data={[...Array.from({ length: 28 }, (_, i) => ({ value: String(i + 1), label: String(i + 1) })),
                  { value: '0', label: t('agenda.ultimo-dia') }]}
                onChange={(v) => set({ dayOfMonth: Number(v ?? 1) })} />
            )}
            <TextInput type="time" label={t('agenda.campo.hora', { timezone: options.timezone })} value={f.time}
              onChange={(e) => set({ time: e.currentTarget.value })} />
          </Group>
          <Group grow align="flex-start">
            <Select label={t('agenda.campo.formato')} allowDeselect={false} value={f.format}
              data={options.formats.map((v) => ({ value: v, label: formato(v) }))}
              onChange={(v) => set({ format: (v ?? f.format) as ScheduleRequest['format'] })} />
            <Select label={t('agenda.campo.canal')} allowDeselect={false} value={f.channel || null}
              data={options.channels.map((c) => ({ value: c.key, label: c.name }))} onChange={(v) => set({ channel: v ?? '' })} />
          </Group>
          <Checkbox.Group label={t('agenda.campo.grupos')} value={f.groups} onChange={(v) => set({ groups: v })}>
            <Group gap="md" mt={4}>{options.groups.map((g) => <Checkbox key={g.id} value={g.id} label={g.name} />)}</Group>
          </Checkbox.Group>
          <Text size="sm" style={{ color: chrome.dimmed }}>{t('agenda.lead')}</Text>
          <Group gap="xs">
            <Button type="submit" size="xs" loading={salvando} disabled={f.groups.length === 0 || !f.channel}>{t('agenda.salvar')}</Button>
            {editando && <Button size="xs" variant="default" onClick={() => { setEditando(null); setForm(formularioVazio(options)); }}>{t('editor.cancelar')}</Button>}
          </Group>
        </Stack>
      </form>

      <Title order={4}>{t('agenda.historico')}</Title>
      <div style={{ overflowX: 'auto', border: `1px solid ${chrome.border}`, borderRadius: 8 }}>
        <Table data-testid="schedule-history" verticalSpacing="xs">
          <Table.Thead><Table.Tr>
            {['quando', 'grupo', 'versao', 'destinatarios', 'tentativa', 'resultado', 'codigo'].map((c) => <Table.Th key={c}>{t(`agenda.historico.${c}`)}</Table.Th>)}
          </Table.Tr></Table.Thead>
          <Table.Tbody>
            {(historico ?? []).length === 0 && <Table.Tr><Table.Td colSpan={7}><Text size="sm" style={{ color: chrome.dimmed }}>{t('agenda.historico.vazio')}</Text></Table.Td></Table.Tr>}
            {(historico ?? []).map((h) => (
              <Table.Tr key={h.id} data-delivery={h.id}>
                <Table.Td style={{ fontVariantNumeric: 'tabular-nums', whiteSpace: 'nowrap' }}>{dataHora.format(new Date(h.occurrence))}</Table.Td>
                <Table.Td>{grupo(h.groupId)}</Table.Td>
                <Table.Td>{h.releaseNumber ?? '—'}</Table.Td>
                <Table.Td style={{ fontVariantNumeric: 'tabular-nums' }}>{h.recipients}</Table.Td>
                <Table.Td style={{ fontVariantNumeric: 'tabular-nums' }}>{h.attempt}</Table.Td>
                <Table.Td><Badge tt="none" variant="default" styles={{ root: { background: chrome.hover, color: h.status === 'sent' ? chrome.positive : chrome.text } }}>
                  {t(`agenda.resultado.${h.status}`)}</Badge></Table.Td>
                <Table.Td>{h.errorCode ? <code>{h.errorCode}</code> : '—'}</Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </div>
    </Stack>
  );
}
