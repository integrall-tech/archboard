// Catálogo de datasets do usuário, carregado uma vez por editor e compartilhado entre as abas.
import { useEffect, useState } from 'react';
import { Button, Stack, Text } from '@mantine/core';
import { problemMessage } from '../api/cliente';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { DatasetInfo } from '../api/tipos';

export type DatasetsState = { status: 'loading' } | { status: 'error'; error: unknown; retry: () => void } | { status: 'ready'; list: DatasetInfo[] };

export function useDatasets(): DatasetsState {
  const { api } = useArchBoard();
  const [state, setState] = useState<DatasetsState>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    const c = new AbortController();
    setState({ status: 'loading' });
    api.listDatasets({ signal: c.signal }).then(
      (list) => !c.signal.aborted && setState({ status: 'ready', list: [...list].sort((a, b) => a.key.localeCompare(b.key)) }),
      (error) => !c.signal.aborted && setState({ status: 'error', error, retry: () => setAttempt((n) => n + 1) }),
    );
    return () => c.abort();
  }, [api, attempt]);
  return state;
}

/** Falha ao carregar o catálogo: o que falhou, o motivo e nova tentativa. */
export function ErroDoCatalogo({ state }: { state: Extract<DatasetsState, { status: 'error' }> }) {
  const { i18n } = useArchBoard();
  return (
    <Stack gap={6} role="alert" data-testid="datasets-error">
      <Text size="sm" fw={500}>{i18n.t('editor.datasets.erro')}</Text>
      <Text size="xs">{problemMessage(state.error, i18n.t)}</Text>
      <Button size="compact-xs" variant="default" onClick={state.retry} style={{ alignSelf: 'flex-start' }}>{i18n.t('widget.tentar-de-novo')}</Button>
    </Stack>
  );
}
