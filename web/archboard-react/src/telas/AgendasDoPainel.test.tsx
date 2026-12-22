import { describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, within } from '@testing-library/react';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider } from '../provider/ArchBoardProvider';
import { DashboardSchedules, formularioVazio } from './AgendasDoPainel';
import ptBR from '../i18n/mensagens/pt-BR.json';
import enUS from '../i18n/mensagens/en-US.json';
import es from '../i18n/mensagens/es.json';

const esperar = (ms = 40) => act(async () => { await new Promise((r) => setTimeout(r, ms)); });

const OPCOES = {
  groups: [{ id: 'rev-sul', name: 'Revenda Sul' }, { id: 'rev-norte', name: 'Revenda Norte' }],
  channels: [{ key: 'email', name: 'E-mail' }, { key: 'whatsapp', name: 'WhatsApp' }],
  formats: ['png', 'pdf'],
  timezone: 'America/Sao_Paulo',
};
const agenda = (id: string, extra: Record<string, unknown> = {}) => ({
  id, dashboardId: 'd1', frequency: 'weekly', dayOfWeek: 'monday', dayOfMonth: null, time: '07:00', format: 'pdf',
  groups: ['rev-sul'], channel: 'email', active: true, nextRunAt: '2026-12-28T10:00:00Z', createdBy: 'marina',
  createdAt: '2026-12-01T12:00:00Z', updatedAt: '2026-12-01T12:00:00Z', ...extra,
});

function servidor(opcoes: { recusa?: { status: number; code: string } } = {}) {
  const chamadas: { metodo: string; url: string; corpo?: unknown }[] = [];
  let lista = [agenda('a1'), agenda('a2', { frequency: 'monthly', dayOfWeek: null, dayOfMonth: 0, time: '18:30', format: 'png', active: false, nextRunAt: null, groups: ['rev-sul', 'rev-norte'], channel: 'whatsapp' })];
  const envios = [
    { id: 'e1', occurrence: '2026-12-21T10:00:00Z', startedAt: '2026-12-21T10:00:01Z', finishedAt: '2026-12-21T10:00:09Z', releaseId: 'r3', releaseNumber: 3,
      groupId: 'rev-sul', recipients: 4, attempt: 1, status: 'sent', errorCode: null, retryAt: null },
    { id: 'e2', occurrence: '2026-12-14T10:00:00Z', startedAt: '2026-12-14T10:00:01Z', finishedAt: '2026-12-14T10:00:30Z', releaseId: 'r3', releaseNumber: 3,
      groupId: 'rev-sul', recipients: 4, attempt: 3, status: 'failed', errorCode: 'schedule.channel.failed', retryAt: null },
  ];
  const json = (s: number, b?: unknown, tipo = 'application/json') => new Response(b === undefined ? null : JSON.stringify(b), { status: s, headers: { 'Content-Type': tipo } });
  const fetch = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
    const u = String(url);
    const metodo = init?.method ?? 'GET';
    const corpo = init?.body ? JSON.parse(String(init.body)) : undefined;
    chamadas.push({ metodo, url: u, corpo });
    if (opcoes.recusa && metodo !== 'GET') {
      return json(opcoes.recusa.status, { code: opcoes.recusa.code, status: opcoes.recusa.status, title: 'recusa' }, 'application/problem+json');
    }
    if (u === '/api/schedules/options') return json(200, OPCOES);
    if (u === '/api/schedules?dashboardId=d1') return json(200, lista);
    if (u.endsWith('/deliveries')) return json(200, u.includes('/a1/') ? envios : []);
    if (u === '/api/schedules' && metodo === 'POST') {
      const nova = agenda('a3', corpo as Record<string, unknown>);
      lista = [...lista, nova];
      return json(201, nova);
    }
    const m = /\/api\/schedules\/(a\d)(\/(pause|resume))?$/.exec(u);
    if (m) {
      const id = m[1]!;
      if (metodo === 'DELETE') { lista = lista.filter((a) => a.id !== id); return json(204); }
      lista = lista.map((a) => (a.id !== id ? a : m[3] ? { ...a, active: m[3] === 'resume' } : { ...a, ...(corpo as object) }));
      return json(200, lista.find((a) => a.id === id));
    }
    return json(404, { code: 'resource.not-found', status: 404 }, 'application/problem+json');
  });
  return { fetch: fetch as unknown as typeof globalThis.fetch, chamadas };
}

function montar(fetch: typeof globalThis.fetch, locale = 'pt-BR') {
  render(
    <MantineProvider>
      <ArchBoardProvider baseUrl="/api" fetch={fetch} locale={locale}><DashboardSchedules dashboardId="d1" /></ArchBoardProvider>
    </MantineProvider>,
  );
}

const linhas = (testId: string) => [...screen.getByTestId(testId).querySelectorAll<HTMLElement>('tbody tr')];

describe('agendas do painel', () => {
  it('lista as agendas com quando, formato, grupos, canal, estado e próximo; o histórico da primeira', async () => {
    montar(servidor().fetch);
    await esperar();
    const [a1, a2] = linhas('schedules-table');
    expect(a1!.textContent).toContain('Semanal · segunda-feira · 07:00');
    expect(a1!.textContent).toContain('PDF');
    expect(a1!.textContent).toContain('Revenda Sul');
    expect(a1!.textContent).toContain('E-mail');
    expect(a1!.textContent).toContain('Ativa');
    // Próximo envio no fuso do tenant: 10:00 UTC é 07:00 em São Paulo.
    expect(a1!.textContent).toContain('07:00');
    expect(a2!.textContent).toContain('Mensal · último dia do mês · 18:30');
    expect(a2!.textContent).toContain('Imagem');
    expect(a2!.textContent).toContain('Revenda Sul, Revenda Norte');
    expect(a2!.textContent).toContain('Pausada');
    const historico = linhas('schedule-history');
    expect(historico).toHaveLength(2);
    expect(historico[0]!.textContent).toContain('Enviado');
    expect(historico[1]!.textContent).toContain('Falhou');
    expect(historico[1]!.textContent).toContain('schedule.channel.failed');
    expect(historico[1]!.textContent).toContain('3');
    // Clicar noutra agenda troca o histórico.
    fireEvent.click(a2!);
    await esperar();
    expect(screen.getByTestId('schedule-history').textContent).toContain('Nenhum envio ainda.');
  });

  it('cria a agenda com só os campos da frequência escolhida', async () => {
    const s = servidor();
    montar(s.fetch);
    await esperar();
    const form = screen.getByTestId('schedule-form');
    expect(within(form).getByLabelText('Hora (fuso do tenant: America/Sao_Paulo)')).toBeTruthy();
    const salvar = within(form).getByRole('button', { name: 'Salvar agenda' }) as HTMLButtonElement;
    // Sem grupo, não salva.
    expect(salvar.disabled).toBe(true);
    fireEvent.click(within(form).getByLabelText('Revenda Norte'));
    fireEvent.change(within(form).getByLabelText('Hora (fuso do tenant: America/Sao_Paulo)'), { target: { value: '08:15' } });
    fireEvent.click(salvar);
    await esperar();
    const post = s.chamadas.find((c) => c.metodo === 'POST' && c.url === '/api/schedules');
    expect(post?.corpo).toEqual({ dashboardId: 'd1', frequency: 'weekly', dayOfWeek: 'monday', dayOfMonth: null, time: '08:15', format: 'pdf',
      groups: ['rev-norte'], channel: 'email' });
    expect(linhas('schedules-table')).toHaveLength(3);
  });

  it('pausa, retoma, altera e exclui em dois cliques', async () => {
    const s = servidor();
    montar(s.fetch);
    await esperar();
    const a1 = () => linhas('schedules-table')[0]!;
    fireEvent.click(within(a1()).getByRole('button', { name: 'Pausar' }));
    await esperar();
    expect(s.chamadas.some((c) => c.metodo === 'POST' && c.url === '/api/schedules/a1/pause')).toBe(true);
    expect(a1().textContent).toContain('Pausada');
    fireEvent.click(within(a1()).getByRole('button', { name: 'Retomar' }));
    await esperar();
    expect(a1().textContent).toContain('Ativa');

    fireEvent.click(within(a1()).getByRole('button', { name: 'Alterar' }));
    const form = screen.getByTestId('schedule-form');
    expect(form.textContent).toContain('Alterar agenda');
    fireEvent.change(within(form).getByLabelText('Hora (fuso do tenant: America/Sao_Paulo)'), { target: { value: '09:00' } });
    fireEvent.click(within(form).getByRole('button', { name: 'Salvar agenda' }));
    await esperar();
    const put = s.chamadas.find((c) => c.metodo === 'PUT');
    expect(put?.url).toBe('/api/schedules/a1');
    expect((put?.corpo as { time: string }).time).toBe('09:00');
    expect(a1().textContent).toContain('09:00');

    fireEvent.click(within(a1()).getByRole('button', { name: 'Excluir' }));
    expect(s.chamadas.some((c) => c.metodo === 'DELETE')).toBe(false);
    fireEvent.click(within(a1()).getByRole('button', { name: 'Excluir de vez' }));
    await esperar();
    expect(s.chamadas.some((c) => c.metodo === 'DELETE' && c.url === '/api/schedules/a1')).toBe(true);
    expect(linhas('schedules-table')).toHaveLength(1);
  });

  it('a recusa do servidor aparece com a mensagem do código', async () => {
    montar(servidor({ recusa: { status: 409, code: 'schedule.limit' } }).fetch);
    await esperar();
    fireEvent.click(within(linhas('schedules-table')[0]!).getByRole('button', { name: 'Pausar' }));
    await esperar();
    expect(screen.getByRole('alert').textContent).toBeTruthy();
    expect(linhas('schedules-table')[0]!.textContent).toContain('Ativa');
  });

  it('formulário vazio: semanal, segunda, 07:00, PDF quando liberado, primeiro canal, sem grupo', () => {
    expect(formularioVazio(OPCOES)).toEqual({ frequency: 'weekly', dayOfWeek: 'monday', dayOfMonth: null, time: '07:00', format: 'pdf', groups: [], channel: 'email' });
    expect(formularioVazio({ ...OPCOES, formats: ['png'], channels: [] }).format).toBe('png');
  });

  it('os textos da agenda existem nos três idiomas', () => {
    const chaves = Object.keys(ptBR).filter((k) => k.startsWith('agenda.') || k === 'telas.paineis.agendar');
    expect(chaves.length).toBeGreaterThan(40);
    for (const m of [enUS, es] as Record<string, string>[]) {
      for (const k of chaves) expect(m[k], k).toBeTruthy();
    }
  });

  it('em inglês, com o dia da semana do idioma', async () => {
    montar(servidor().fetch, 'en-US');
    await esperar();
    expect(linhas('schedules-table')[0]!.textContent).toContain('Weekly · Monday · 07:00');
    expect(screen.getByTestId('schedule-form').textContent).toContain('New schedule');
  });
});
