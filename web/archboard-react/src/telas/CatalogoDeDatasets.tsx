// Catálogo de datasets (tarefas 7.2 e 7.3; contrato de telas, `datasets`: `datasets-table` e
// `dataset-detail`). Lista, detalhe com parâmetros e campos de saída, e, para quem gere datasets, formulário,
// exclusão, invalidação de cache e as conexões SQL. O painel referencia datasets por chave; o SQL, a URL e
// as credenciais ficam no servidor.
import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, Center, Group, Loader, Stack, Table, Tabs, Text, TextInput, Title, UnstyledButton } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { ConnectionInfo, DatasetDocument, DatasetInfo } from '../api/tipos';
import { useStrongColor } from '../editor/cores';
import { Conexoes } from './Conexoes';
import { Erro } from './Erro';
import { FormDataset } from './FormDataset';
import { useChrome } from './useChrome';
import { useAlturaVisivel } from './useAlturaVisivel';

type Load = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; list: DatasetInfo[]; connections: ConnectionInfo[] | null };

export function DatasetCatalog() {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const strong = useStrongColor();
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [selected, setSelected] = useState<string | null>(null);
  const [mode, setMode] = useState<'view' | 'edit' | 'new'>('view');
  const [query, setQuery] = useState('');
  const [confirm, setConfirm] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const detalhe = useAlturaVisivel();

  const reload = useCallback(async () => {
    try {
      const list = await api.listDatasets();
      // Quem não gere datasets não vê as conexões (403): a aba some.
      const connections = await api.listConnections().catch(() => null);
      setLoad({ status: 'ready', list: [...list].sort((a, b) => a.key.localeCompare(b.key)), connections });
    } catch (e) {
      setLoad({ status: 'error', error: e });
    }
  }, [api]);
  useEffect(() => { void reload(); }, [reload]);

  const list = load.status === 'ready' ? load.list : [];
  const manager = load.status === 'ready' && load.connections !== null;
  const rows = useMemo(() => {
    const q = query.trim().toLowerCase();
    return list.filter((d) => !q || d.key.toLowerCase().includes(q) || d.name.toLowerCase().includes(q));
  }, [list, query]);
  const current = list.find((d) => d.key === selected) ?? rows[0];
  const editable = manager && current?.document && current.origin !== 'PLATFORM';

  const scopeText = (d: DatasetInfo) => [
    t(`telas.dataset.tenant.${d.tenantRule ?? 'required'}`),
    d.byAttribute ? t('telas.dataset.por-atributo', { attribute: d.attribute ?? '' }) : null,
  ].filter(Boolean).join(' · ');
  const cacheText = (d: DatasetInfo) => (d.document?.cache?.ttlSeconds ? t('telas.dataset.cache-s', { n: d.document.cache.ttlSeconds }) : '—');
  const run = async (action: () => Promise<void>) => {
    setError(null);
    setNotice(null);
    try { await action(); } catch (e) { setError(e); }
  };
  const saved = async (doc: DatasetDocument) => {
    await api.saveDataset(doc.key, doc);
    setMode('view');
    setSelected(doc.key);
    await reload();
  };

  if (load.status === 'loading') return <div data-screen="datasets" data-state="loading"><Center p="xl"><Loader aria-label={t('telas.carregando')} /></Center></div>;
  if (load.status === 'error') {
    return <div data-screen="datasets" data-state="error"><Stack align="center" p="xl" role="alert"><Text size="sm">{problemMessage(load.error, t)}</Text>
      <Button size="xs" variant="default" onClick={() => { setLoad({ status: 'loading' }); void reload(); }}>{t('widget.tentar-de-novo')}</Button></Stack></div>;
  }

  const catalogo = (
    <div style={{ display: 'grid', gridTemplateColumns: 'minmax(0, 3fr) minmax(320px, 2fr)', gap: 16, alignItems: 'start' }}>
      <Stack gap="xs">
        <Group justify="space-between">
          <TextInput size="xs" w={260} type="search" aria-label={t('telas.datasets.buscar')} placeholder={t('telas.datasets.buscar')}
            value={query} onChange={(e) => setQuery(e.currentTarget.value)} />
          {manager && <Button size="xs" color={strong} autoContrast data-testid="new-dataset" onClick={() => { setMode('new'); setError(null); }}>{t('telas.dataset.novo')}</Button>}
        </Group>
        <div style={{ overflowX: 'auto', border: `1px solid ${chrome.border}`, borderRadius: 8 }}>
          <Table data-testid="datasets-table" highlightOnHover verticalSpacing="xs">
            <Table.Thead><Table.Tr>
              {['chave', 'tipo', 'escopo', 'cache'].map((c) => <Table.Th key={c}>{t(`telas.datasets.coluna.${c}`)}</Table.Th>)}
            </Table.Tr></Table.Thead>
            <Table.Tbody>
              {rows.length === 0 && <Table.Tr><Table.Td colSpan={4}><Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.datasets.vazio')}</Text></Table.Td></Table.Tr>}
              {rows.map((d) => (
                <Table.Tr key={d.key} data-dataset={d.key} data-selected={d.key === current?.key}
                  style={{ cursor: 'pointer', background: d.key === current?.key ? chrome.hover : undefined }}
                  onClick={() => { setSelected(d.key); setMode('view'); setConfirm(false); setError(null); setNotice(null); }}>
                  <Table.Td>
                    <UnstyledButton style={{ fontFamily: 'monospace', fontSize: 13, color: chrome.text, textDecoration: 'underline', textUnderlineOffset: 3 }}
                      onClick={(e) => { e.stopPropagation(); setSelected(d.key); setMode('view'); setConfirm(false); }}>{d.key}</UnstyledButton>
                  </Table.Td>
                  <Table.Td><Badge tt="none" size="sm" variant="default" styles={{ root: { background: chrome.hover, color: chrome.text } }}>{d.type}</Badge>
                    {d.origin === 'PLATFORM' && <Text span size="xs" ml={6} style={{ color: chrome.dimmed }}>{t('telas.datasets.plataforma')}</Text>}</Table.Td>
                  <Table.Td>{scopeText(d)}</Table.Td>
                  <Table.Td>{cacheText(d)}</Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </div>
      </Stack>

      {/* O detalhe e o formulário rolam por dentro, grudados no alto da janela; a página não se alonga. */}
      <div data-testid="dataset-detail" ref={detalhe.ref}
        style={{ border: `1px solid ${chrome.border}`, borderRadius: 8, padding: 12, position: 'sticky', top: 16,
          maxHeight: detalhe.altura, overflowY: 'auto', overscrollBehavior: 'contain' }}>
        {mode === 'new' && <FormDataset connections={load.connections ?? []} onSave={saved} onCancel={() => setMode('view')} />}
        {mode === 'edit' && current?.document && (
          <FormDataset key={current.key} initial={current.document} connections={load.connections ?? []} onSave={saved} onCancel={() => setMode('view')} />
        )}
        {mode === 'view' && !current && <Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.datasets.selecione')}</Text>}
        {mode === 'view' && current && (
          <Stack gap="xs">
            <Title order={4}>{current.name}</Title>
            <dl style={{ display: 'grid', gridTemplateColumns: 'auto 1fr', gap: '4px 12px', margin: 0, fontSize: 14 }}>
              <dt>{t('telas.datasets.coluna.chave')}</dt><dd style={{ margin: 0, fontFamily: 'monospace' }}>{current.key}</dd>
              <dt>{t('telas.datasets.coluna.tipo')}</dt><dd style={{ margin: 0 }}>{current.type}</dd>
              <dt>{t('telas.datasets.coluna.escopo')}</dt><dd style={{ margin: 0 }}>{scopeText(current)}</dd>
              {current.document?.connection && <><dt>{t('telas.dataset.conexao')}</dt><dd style={{ margin: 0, fontFamily: 'monospace' }}>{current.document.connection}</dd></>}
              {current.document?.limits && <><dt>{t('telas.dataset.limites')}</dt><dd style={{ margin: 0 }}>
                {[current.document.limits.maxRows && t('telas.datasets.linhas-n', { n: current.document.limits.maxRows }),
                  current.document.limits.timeoutSeconds && t('telas.datasets.segundos-n', { n: current.document.limits.timeoutSeconds })].filter(Boolean).join(' · ')}</dd></>}
            </dl>
            <Text size="sm" fw={600}>{t('telas.dataset.parametros')}</Text>
            <pre style={{ margin: 0, fontSize: 12 }}>{current.params.length === 0 ? t('telas.dataset.sem-parametros')
              : current.params.map((p) => `${p.name}: ${p.type}${p.required ? ' *' : ''}`).join('\n')}</pre>
            <Text size="sm" fw={600}>{t('telas.dataset.saida')}</Text>
            <pre style={{ margin: 0, fontSize: 12 }}>{current.output.length === 0 ? t('telas.dataset.sem-saida')
              : current.output.map((o) => [o.field, o.type, o.role, o.unit].filter(Boolean).join(' · ')).join('\n')}</pre>
            <Text size="sm" fw={600}>{t('telas.datasets.reservados')}</Text>
            <Text size="xs" style={{ color: chrome.dimmed }}>{t('telas.datasets.reservados-dica')}</Text>
            {notice && <Text size="sm" role="status">{notice}</Text>}
            <Erro error={error} />
            {editable && (confirm
              ? <Group gap={4}>
                  <Button size="xs" color="red.9" onClick={() => void run(async () => { await api.deleteDataset(current.key); setConfirm(false); setSelected(null); await reload(); })}>
                    {t('telas.paineis.confirmar-exclusao')}</Button>
                  <Button size="xs" variant="default" onClick={() => setConfirm(false)}>{t('editor.cancelar')}</Button>
                </Group>
              : <Group gap="xs">
                  <Button size="xs" variant="default" data-testid="edit-dataset" onClick={() => { setMode('edit'); setError(null); }}>{t('telas.editar')}</Button>
                  <Button size="xs" variant="default" onClick={() => void run(async () => { await api.invalidateDatasetCache(current.key); setNotice(t('telas.datasets.cache-limpo')); })}>
                    {t('telas.datasets.limpar-cache')}</Button>
                  <Button size="xs" variant="default" onClick={() => setConfirm(true)}>{t('telas.paineis.excluir')}</Button>
                </Group>)}
          </Stack>
        )}
      </div>
    </div>
  );

  return (
    <Stack data-screen="datasets" data-state="ready" gap="sm" p="md" style={{ ['--mantine-color-dimmed' as string]: chrome.dimmed }}>
      <Title order={2}>{t('telas.datasets.titulo')}</Title>
      <Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.datasets.lead')}</Text>
      {manager
        ? <Tabs defaultValue="datasets">
            <Tabs.List>
              <Tabs.Tab value="datasets">{t('telas.datasets.titulo')}</Tabs.Tab>
              <Tabs.Tab value="connections">{t('telas.conexoes.titulo')}</Tabs.Tab>
            </Tabs.List>
            <Tabs.Panel value="datasets" pt="sm">{catalogo}</Tabs.Panel>
            <Tabs.Panel value="connections" pt="sm"><Conexoes connections={load.connections!} onChanged={reload} /></Tabs.Panel>
          </Tabs>
        : catalogo}
    </Stack>
  );
}
