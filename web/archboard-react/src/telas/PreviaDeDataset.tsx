// Prévia do dataset gravado (RFC-002, seção 4.1; add-http-and-stream-datasets, 4.3 e 4.4). Para quem gere
// datasets: com o escopo de quem pede, sem painel e sem cache. Tipos com linhas: até 20 linhas, ou o erro com o
// código do servidor (host não permitido, redirecionamento…). `stream`: as mensagens que chegam enquanto a prévia
// está aberta, pelo mesmo canal do visualizador.
import { useEffect, useRef, useState } from 'react';
import { Badge, Button, Group, Stack, Table, Text, Textarea, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { DataResponse } from '../api/tipos';
import { Erro } from './Erro';

/** Mensagens guardadas na prévia de tempo real. */
export const PREVIA_MAX_MENSAGENS = 10;

interface Props {
  dataset: string;
  type: string;
}

export function PreviaDeDataset({ dataset, type }: Props) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  return (
    <Stack gap="xs" data-testid="dataset-preview">
      <Title order={6}>{t('telas.previa.titulo')}</Title>
      <Text size="xs" c="dimmed">{t('telas.previa.dica')}</Text>
      {type === 'stream' ? <PreviaDeStream dataset={dataset} /> : <PreviaDeLinhas dataset={dataset} />}
    </Stack>
  );
}

function PreviaDeLinhas({ dataset }: { dataset: string }) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const [params, setParams] = useState('{}');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [result, setResult] = useState<DataResponse | null>(null);
  let parsed: Record<string, unknown> | null = null;
  try {
    const v = JSON.parse(params || '{}');
    parsed = v && typeof v === 'object' && !Array.isArray(v) ? v : null;
  } catch { parsed = null; }

  const testar = async () => {
    setBusy(true);
    setError(null);
    setResult(null);
    try { setResult(await api.previewDataset(dataset, parsed ?? {})); } catch (e) { setError(e); } finally { setBusy(false); }
  };
  return (
    <>
      <Group gap="xs" align="flex-end" wrap="nowrap">
        <Textarea size="xs" style={{ flex: 1 }} label={t('telas.previa.parametros')} autosize minRows={1} maxRows={6} value={params}
          error={parsed === null ? t('telas.dataset.json-objeto') : null} styles={{ input: { fontFamily: 'monospace' } }}
          onChange={(e) => setParams(e.currentTarget.value)} />
        <Button size="xs" variant="default" loading={busy} disabled={parsed === null} data-testid="preview-run" onClick={() => void testar()}>
          {t('telas.previa.testar')}
        </Button>
      </Group>
      <Erro error={error} />
      {result && (
        <div data-testid="preview-result" style={{ overflowX: 'auto' }}>
          <Text size="xs" c="dimmed">{t(result.meta.truncated ? 'telas.previa.linhas-cortadas' : 'telas.previa.linhas', { n: result.rows.length })}</Text>
          <Table verticalSpacing={2} fz="xs">
            <Table.Thead><Table.Tr>{result.fields.map((f) => <Table.Th key={f.field}>{f.field}</Table.Th>)}</Table.Tr></Table.Thead>
            <Table.Tbody>
              {result.rows.map((r, i) => (
                <Table.Tr key={i}>{result.fields.map((f) => <Table.Td key={f.field}>{formatar(r[f.field])}</Table.Td>)}</Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </div>
      )}
    </>
  );
}

function PreviaDeStream({ dataset }: { dataset: string }) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const [ouvindo, setOuvindo] = useState(false);
  const [estado, setEstado] = useState<string | null>(null);
  const [mensagens, setMensagens] = useState<unknown[]>([]);
  const [error, setError] = useState<unknown>(null);
  const controle = useRef<AbortController | null>(null);

  useEffect(() => () => controle.current?.abort(), []);
  const parar = () => {
    controle.current?.abort();
    controle.current = null;
    setOuvindo(false);
  };
  const ouvir = () => {
    const c = new AbortController();
    controle.current = c;
    setOuvindo(true);
    setError(null);
    setMensagens([]);
    api.openStream({ dataset, preview: true }, (e) => {
      if (e.event === 'status') setEstado(String((e.data as { state?: string }).state ?? ''));
      if (e.event === 'data') {
        const rows = ((e.data as { rows?: unknown[] }).rows ?? []);
        setMensagens((l) => [...rows.slice().reverse(), ...l].slice(0, PREVIA_MAX_MENSAGENS));
      }
    }, { signal: c.signal }).catch((e) => { if (!c.signal.aborted) setError(e); }).finally(() => {
      if (controle.current === c) setOuvindo(false);
    });
  };
  return (
    <>
      <Group gap="xs">
        <Button size="xs" variant="default" data-testid="preview-run" onClick={ouvindo ? parar : ouvir}>
          {t(ouvindo ? 'telas.previa.parar' : 'telas.previa.ouvir')}
        </Button>
        {ouvindo && estado && <Badge tt="none" size="sm" variant="default">{t(`telas.previa.estado.${estado}`)}</Badge>}
      </Group>
      <Erro error={error} />
      {ouvindo && (
        <Stack gap={2} data-testid="preview-result">
          {mensagens.length === 0 && <Text size="xs" c="dimmed">{t('telas.previa.aguardando')}</Text>}
          {mensagens.map((m, i) => <Text key={i} size="xs" ff="monospace">{JSON.stringify(m)}</Text>)}
        </Stack>
      )}
    </>
  );
}

function formatar(v: unknown): string {
  if (v === null || v === undefined) return '—';
  return typeof v === 'object' ? JSON.stringify(v) : String(v);
}
