// Página de desenho do envio agendado (ADR-031, item 5; add-scheduled-delivery, tarefa 7.1). O Chromium da
// instalação abre a rota do hospedeiro com este componente e o tíquete no fragmento (#ticket=...). A página abre a
// publicação pelas rotas /display/* com `Authorization: Render`, sem animações (o Chromium pede
// prefers-reduced-motion), e marca o documento como pronto quando todos os widgets terminam:
//   <html data-archboard-snapshot="ready">                         — tudo carregado
//   <html data-archboard-snapshot="error" data-archboard-snapshot-error="<código>"> — algum widget falhou
// O desenho com erro falha no servidor com o código: um painel incompleto não é enviado.
import { useEffect, useMemo, useRef, useState } from 'react';
import type { ApiClient } from '../api/cliente';
import type { Release } from '../api/tipos';
import { ComOutroCliente, useArchBoard } from '../provider/ArchBoardProvider';
import { PainelEmGrade, SUPPORTED_SCHEMA_VERSION } from './DashboardViewer';

/** Atributo do elemento raiz com `ready` ou `error` (contrato com o `archboard-render`). */
export const SNAPSHOT_READY_ATTRIBUTE = 'data-archboard-snapshot';
/** Atributo do elemento raiz com o código do erro, quando a página termina com erro. */
export const SNAPSHOT_ERROR_ATTRIBUTE = 'data-archboard-snapshot-error';

/** Estados do invólucro do widget que deixam o painel incompleto, com o código que vai para o histórico. */
const INCOMPLETO: Record<string, string> = {
  'unknown-type': 'widget.unknown-type',
  'unsupported-version': 'widget.unsupported-version',
  'needs-config': 'widget.needs-config',
};

/** Tempo sem nenhum widget carregando antes de marcar pronto: dá aos gráficos o quadro de desenho. */
const ESTAVEL_MS = 300;

export interface DashboardSnapshotProps {
  /** Tíquete de desenho. Sem ele, o do fragmento da página (`#ticket=<tíquete>`). */
  ticket?: string;
}

/** Tíquete do fragmento `#ticket=...` da página. */
export function ticketFromHash(hash: string): string | undefined {
  const t = new URLSearchParams(hash.replace(/^#/, '')).get('ticket');
  return t && t.length > 0 ? t : undefined;
}

function marcar(estado: 'ready' | 'error', codigo?: string) {
  const raiz = document.documentElement;
  if (codigo) raiz.setAttribute(SNAPSHOT_ERROR_ATTRIBUTE, codigo);
  else raiz.removeAttribute(SNAPSHOT_ERROR_ATTRIBUTE);
  raiz.setAttribute(SNAPSHOT_READY_ATTRIBUTE, estado);
}

function codigoDe(error: unknown, padrao: string): string {
  const code = (error as { code?: unknown } | null)?.code;
  return typeof code === 'string' && code.length > 0 ? code : padrao;
}

/**
 * Situação dos widgets no palco: `loading` enquanto algum carrega; `error` com o código do primeiro que falhou;
 * `done` quando todos terminaram.
 */
export function situacaoDosWidgets(palco: ParentNode, esperados: number): { status: 'loading' } | { status: 'error'; code: string } | { status: 'done' } {
  const frames = Array.from(palco.querySelectorAll<HTMLElement>('[data-testid^="widget-"][data-state]'));
  // Painel com widgets e nenhum na tela ainda: não é pronto (um palco vazio iria como painel em branco).
  if (esperados > 0 && frames.length === 0) return { status: 'loading' };
  for (const f of frames) {
    const s = f.getAttribute('data-state') ?? '';
    if (s === 'error') return { status: 'error', code: f.getAttribute('data-error-code') || 'widget.error' };
    if (INCOMPLETO[s]) return { status: 'error', code: INCOMPLETO[s] };
  }
  if (palco.querySelector('[data-state="render-error"]')) return { status: 'error', code: 'widget.render-error' };
  if (frames.some((f) => f.getAttribute('data-state') === 'loading')) return { status: 'loading' };
  return { status: 'done' };
}

type Estado = { status: 'loading' } | { status: 'error'; code: string } | { status: 'ready'; release: Release };

export function DashboardSnapshot({ ticket }: DashboardSnapshotProps) {
  const { api } = useArchBoard();
  const [efetivo] = useState(() => ticket ?? (typeof location === 'undefined' ? undefined : ticketFromHash(location.hash)));
  const cliente = useMemo<ApiClient | null>(() => (efetivo ? api.forRender(efetivo) : null), [api, efetivo]);
  const [estado, setEstado] = useState<Estado>(() => (efetivo ? { status: 'loading' } : { status: 'error', code: 'render.ticket.missing' }));
  const palco = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!cliente) return undefined;
    const controller = new AbortController();
    cliente.getRelease('', { signal: controller.signal }).then(
      (release) => {
        if (controller.signal.aborted) return;
        const v = release.document?.schemaVersion;
        if (typeof v !== 'number' || v > SUPPORTED_SCHEMA_VERSION) setEstado({ status: 'error', code: 'dashboard.schema.unsupported' });
        else setEstado({ status: 'ready', release });
      },
      (error: unknown) => { if (!controller.signal.aborted) setEstado({ status: 'error', code: codigoDe(error, 'render.failed') }); },
    );
    return () => controller.abort();
  }, [cliente]);

  // Erro antes do painel (tíquete ausente, recusado, esquema novo): marca já.
  useEffect(() => {
    if (estado.status === 'error') marcar('error', estado.code);
  }, [estado]);

  // Painel na tela: observa os widgets até todos terminarem; marca uma vez só.
  useEffect(() => {
    if (estado.status !== 'ready' || !palco.current) return undefined;
    const alvo = palco.current;
    const esperados = estado.release.document?.widgets?.length ?? 0;
    let feito = false;
    let espera: ReturnType<typeof setTimeout> | undefined;
    const conferir = () => {
      if (feito) return;
      const s = situacaoDosWidgets(alvo, esperados);
      if (espera) { clearTimeout(espera); espera = undefined; }
      if (s.status === 'error') { feito = true; marcar('error', s.code); return; }
      if (s.status === 'loading') return;
      espera = setTimeout(() => {
        if (feito) return;
        const ainda = situacaoDosWidgets(alvo, esperados);
        if (ainda.status === 'loading') return;
        feito = true;
        if (ainda.status === 'error') marcar('error', ainda.code);
        else {
          const fontes = typeof document !== 'undefined' && document.fonts ? document.fonts.ready : Promise.resolve();
          void fontes.then(() => marcar('ready'));
        }
      }, ESTAVEL_MS);
    };
    const observador = new MutationObserver(conferir);
    observador.observe(alvo, { subtree: true, childList: true, attributes: true, attributeFilter: ['data-state'] });
    conferir();
    return () => { observador.disconnect(); if (espera) clearTimeout(espera); };
  }, [estado]);

  return (
    <div ref={palco} data-screen="snapshot" data-state={estado.status}>
      {estado.status === 'ready' && (
        <ComOutroCliente api={cliente!}>
          <PainelEmGrade doc={estado.release.document} source={{ releaseId: estado.release.id }} hostVariables={undefined}
            onEvent={undefined} desenho />
        </ComOutroCliente>
      )}
    </div>
  );
}
