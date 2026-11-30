// Catálogo de datasets do usuário, carregado uma vez por editor e compartilhado entre as abas.
import { useEffect, useState } from 'react';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { DatasetInfo } from '../api/tipos';

export type DatasetsState = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; list: DatasetInfo[] };

export function useDatasets(): DatasetsState {
  const { api } = useArchBoard();
  const [state, setState] = useState<DatasetsState>({ status: 'loading' });
  useEffect(() => {
    const c = new AbortController();
    api.listDatasets({ signal: c.signal }).then(
      (list) => !c.signal.aborted && setState({ status: 'ready', list: [...list].sort((a, b) => a.key.localeCompare(b.key)) }),
      (error) => !c.signal.aborted && setState({ status: 'error', error }),
    );
    return () => c.abort();
  }, [api]);
  return state;
}
