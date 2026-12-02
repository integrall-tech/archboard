// Exibição de telão pelo link (ADR-024; pacote add-free-canvas, tarefa 5.3). O token vem do fragmento da
// página (#t=...), que o navegador não envia ao servidor, e vai à API só no cabeçalho
// `Authorization: Display`. Revogado, vencido ou inválido: a tela troca pelo aviso de acesso encerrado.
import { useEffect, useMemo, useState } from 'react';
import { Button, Center, Loader, Stack, Text, Title } from '@mantine/core';
import type { ApiClient } from '../api/cliente';
import { problemMessage } from '../api/cliente';
import { ArchBoardProblem } from '../api/problema';
import type { Release } from '../api/tipos';
import { ComOutroCliente, useArchBoard } from '../provider/ArchBoardProvider';
import { PainelEmGrade, SUPPORTED_SCHEMA_VERSION } from './DashboardViewer';

/** Códigos do servidor que encerram a exibição: não adianta tentar de novo. */
export const DISPLAY_ENDED_CODES: readonly string[] = ['display.link.invalid', 'display.link.revoked', 'display.link.expired'];

export interface DashboardDisplayProps {
  /**
   * Token do link. Sem ele, o do fragmento da página (`#t=<token>`), que é como o link de exibição chega.
   * Não passe o token pela query string: ela vai ao servidor e aos logs.
   */
  token?: string;
  /** Avisado quando o acesso termina (link revogado, vencido ou inválido), com o código do servidor. */
  onAccessEnded?: (code: string) => void;
}

/** Token do fragmento `#t=...` da página. */
export function tokenFromHash(hash: string): string | undefined {
  const t = new URLSearchParams(hash.replace(/^#/, '')).get('t');
  return t && t.length > 0 ? t : undefined;
}

/** Onde o token fica entre recargas da mesma aba, fora da barra de endereço. */
export const DISPLAY_TOKEN_STORAGE_KEY = 'archboard.display-token';

/**
 * Token da página: o do fragmento, que é retirado da barra de endereço (ADR-024, item 2) e guardado na
 * sessão da aba, para a TV que recarrega a página continuar exibindo; sem fragmento, o da sessão.
 */
function tokenDaPagina(): string | undefined {
  if (typeof location === 'undefined') return undefined;
  const doFragmento = tokenFromHash(location.hash);
  if (doFragmento) {
    try { sessionStorage.setItem(DISPLAY_TOKEN_STORAGE_KEY, doFragmento); } catch { /* sem armazenamento: só esta carga */ }
    history.replaceState(history.state, '', location.pathname + location.search);
    return doFragmento;
  }
  try { return sessionStorage.getItem(DISPLAY_TOKEN_STORAGE_KEY) ?? undefined; } catch { return undefined; }
}

type Estado =
  | { status: 'loading' }
  | { status: 'error'; error: unknown }
  | { status: 'ended'; error: unknown }
  | { status: 'ready'; release: Release };

function encerra(error: unknown): boolean {
  const code = (error as { code?: unknown } | null)?.code;
  return typeof code === 'string' && DISPLAY_ENDED_CODES.includes(code);
}

export function DashboardDisplay({ token, onAccessEnded }: DashboardDisplayProps) {
  const { api, i18n } = useArchBoard();
  const [daPagina] = useState(() => (token === undefined ? tokenDaPagina() : undefined));
  const efetivo = token ?? daPagina;
  const [estado, setEstado] = useState<Estado>(() => (efetivo ? { status: 'loading' }
    : { status: 'ended', error: new ArchBoardProblem({ status: 0, code: 'display.link.invalid' }) }));
  const [tentativa, setTentativa] = useState(0);

  // Toda chamada passa por aqui: a recusa do link em qualquer uma (publicação ou dados) encerra a tela.
  const cliente = useMemo<ApiClient | null>(() => {
    if (!efetivo) return null;
    const base = api.forDisplay(efetivo);
    const vigiar = <T,>(p: Promise<T>): Promise<T> => p.catch((error: unknown) => {
      if (encerra(error)) setEstado({ status: 'ended', error });
      throw error;
    });
    return {
      ...base,
      getRelease: (id, ro) => vigiar(base.getRelease(id, ro)),
      getReleaseInSlot: (slot, ro) => vigiar(base.getReleaseInSlot(slot, ro)),
      queryData: (request, ro) => vigiar(base.queryData(request, ro)),
      // Tempo real (ADR-024, adendo): link revogado ou vencido no canal também encerra a tela.
      openStream: (target, onEvent, ro) => vigiar(base.openStream(target, onEvent, ro)),
    };
  }, [api, efetivo]);

  useEffect(() => {
    if (!cliente) return undefined;
    const controller = new AbortController();
    setEstado((e) => (e.status === 'ended' ? e : { status: 'loading' }));
    cliente.getRelease('', { signal: controller.signal }).then(
      (release) => { if (!controller.signal.aborted) setEstado({ status: 'ready', release }); },
      (error: unknown) => {
        if (!controller.signal.aborted && !encerra(error)) setEstado({ status: 'error', error });
      },
    );
    return () => controller.abort();
  }, [cliente, tentativa]);

  const codigoEncerrado = estado.status === 'ended' ? String((estado.error as { code?: unknown }).code) : undefined;
  useEffect(() => {
    if (codigoEncerrado) onAccessEnded?.(codigoEncerrado);
  }, [codigoEncerrado, onAccessEnded]);

  let corpo;
  if (estado.status === 'ended') {
    corpo = (
      <Center h="100%" p="xl">
        <Stack align="center" gap="xs" role="alert" data-testid="display-ended">
          <Title order={2} c="gray.1">{i18n.t('exibicao.acesso-encerrado')}</Title>
          <Text c="gray.4" ta="center">{efetivo ? problemMessage(estado.error, i18n.t) : i18n.t('exibicao.sem-token')}</Text>
        </Stack>
      </Center>
    );
  } else if (estado.status === 'loading') {
    corpo = <Center h="100%"><Loader color="gray.4" aria-label={i18n.t('visualizador.carregando')} /></Center>;
  } else if (estado.status === 'error') {
    corpo = (
      <Center h="100%" p="xl">
        <Stack align="center" gap="xs" role="alert">
          <Text fw={500} c="gray.1">{i18n.t('visualizador.erro-ao-carregar')}</Text>
          <Text size="sm" c="gray.4">{problemMessage(estado.error, i18n.t)}</Text>
          <Button size="xs" variant="default" onClick={() => setTentativa((n) => n + 1)}>{i18n.t('widget.tentar-de-novo')}</Button>
        </Stack>
      </Center>
    );
  } else {
    const doc = estado.release.document;
    corpo = typeof doc?.schemaVersion !== 'number' || doc.schemaVersion > SUPPORTED_SCHEMA_VERSION
      ? <Center h="100%" p="xl"><Text role="alert" c="gray.1">{i18n.t('visualizador.versao-esquema', { version: String(doc?.schemaVersion), known: SUPPORTED_SCHEMA_VERSION })}</Text></Center>
      : (
        <ComOutroCliente api={cliente!}>
          <PainelEmGrade doc={doc} source={{ releaseId: estado.release.id }} hostVariables={undefined} onEvent={undefined} exibicao />
        </ComOutroCliente>
      );
  }
  // Fundo escuro do telão enquanto carrega ou avisa; o painel pinta o próprio fundo.
  return (
    <div data-screen="display" data-state={estado.status}
      style={{ position: 'fixed', inset: 0, background: '#081318', overflow: 'hidden' }}>
      {corpo}
    </div>
  );
}
