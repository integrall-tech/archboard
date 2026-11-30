// Datasets (tarefa 2.3): catálogo visível para o usuário, com parâmetros e o contrato de saída (campo,
// papel, tipo e unidade), para escolher o que ligar aos widgets.
import { useEffect, useState } from 'react';
import { Accordion, Badge, Group, Loader, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { DatasetInfo } from '../api/tipos';
import type { ThemeTokens } from '../contrato/widget';

export function Datasets({ chrome }: { chrome: ThemeTokens }) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const [state, setState] = useState<{ status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; list: DatasetInfo[] }>({ status: 'loading' });
  useEffect(() => {
    const c = new AbortController();
    api.listDatasets({ signal: c.signal }).then(
      (list) => !c.signal.aborted && setState({ status: 'ready', list: [...list].sort((a, b) => a.key.localeCompare(b.key)) }),
      (error) => !c.signal.aborted && setState({ status: 'error', error }),
    );
    return () => c.abort();
  }, [api]);

  if (state.status === 'loading') return <Loader size="sm" aria-label={t('editor.datasets.carregando')} />;
  if (state.status === 'error') return <Text size="sm" role="alert">{problemMessage(state.error, t)}</Text>;
  if (state.list.length === 0) return <Text size="sm" style={{ color: chrome.dimmed }}>{t('editor.datasets.nenhum')}</Text>;
  return (
    <Accordion variant="contained" chevronPosition="left" data-testid="datasets-list">
      {state.list.map((d) => (
        <Accordion.Item key={d.key} value={d.key} data-dataset={d.key}>
          <Accordion.Control>
            <Text size="sm" fw={500} truncate>{d.name}</Text>
            <Text size="xs" style={{ color: chrome.dimmed, fontFamily: 'monospace' }} truncate>{d.key}</Text>
          </Accordion.Control>
          <Accordion.Panel>
            <Stack gap={6}>
              <Text size="xs" fw={600}>{t('editor.datasets.parametros')}</Text>
              {d.params.length === 0
                ? <Text size="xs" style={{ color: chrome.dimmed }}>{t('editor.datasets.sem-parametros')}</Text>
                : d.params.map((p) => (
                  <Text key={p.name} size="xs" style={{ fontFamily: 'monospace' }}>
                    {p.name} · {p.type}{p.required ? ` · ${t('editor.datasets.obrigatorio')}` : ''}
                  </Text>
                ))}
              <Text size="xs" fw={600}>{t('editor.datasets.saida')}</Text>
              {d.output.map((f) => (
                <Group key={f.field} gap={4} wrap="nowrap">
                  <Text size="xs" style={{ fontFamily: 'monospace' }}>{f.field}</Text>
                  {f.role && <Badge size="xs" variant="outline" styles={{ root: { color: chrome.text, borderColor: chrome.border, textTransform: 'none' } }}>{t(`editor.papel.${f.role}`)}</Badge>}
                  {f.unit && <Text size="xs" style={{ color: chrome.dimmed }}>{f.unit}</Text>}
                </Group>
              ))}
            </Stack>
          </Accordion.Panel>
        </Accordion.Item>
      ))}
    </Accordion>
  );
}
