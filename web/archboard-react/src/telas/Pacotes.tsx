// Pacotes na tela `templates` (add-templates-packages-server, C.5; contrato de telas, `open-import` e
// `import-report`). Importar: o arquivo é analisado e o relatório aparece antes de gravar; o usuário escolhe,
// por painel, criar cópia, substituir ou ignorar, e a importação envia o arquivo de novo (sem estado no
// servidor, ADR-012 adendo; tudo ou nada, ADR-028). Exportar: os painéis marcados viram um ZIP para baixar.
import { useEffect, useState } from 'react';
import { Button, Checkbox, FileButton, Group, List, Select, Stack, Table, Text, Title } from '@mantine/core';
import { Dialogo } from './Dialogo';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { DashboardSummary, PackageChoice, PackageImportResult, PackageReport } from '../api/tipos';
import { useStrongColor } from '../editor/cores';
import { useChrome } from './useChrome';

/** Escolha padrão: painel novo é criado; em conflito, cria cópia (como no protótipo). */
function escolhasIniciais(r: PackageReport): Record<string, PackageChoice | 'create'> {
  return Object.fromEntries(r.dashboards.map((d) => [d.id, d.status === 'conflict' ? 'copy' : 'create']));
}

export function SecaoDePacotes() {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const strong = useStrongColor();
  const [arquivo, setArquivo] = useState<File | null>(null);
  const [relatorio, setRelatorio] = useState<PackageReport | null>(null);
  const [escolhas, setEscolhas] = useState<Record<string, PackageChoice | 'create'>>({});
  const [resultado, setResultado] = useState<PackageImportResult | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [exportar, setExportar] = useState(false);

  const analisar = async (f: File | null) => {
    if (!f) return;
    setError(null);
    setResultado(null);
    setBusy(true);
    try {
      const r = await api.analyzePackage(f);
      setArquivo(f);
      setEscolhas(escolhasIniciais(r));
      setRelatorio(r);
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  };

  const importar = async () => {
    if (!arquivo || !relatorio) return;
    setBusy(true);
    setError(null);
    try {
      // "create" é o padrão do servidor para painel novo: não vai na consulta.
      const enviadas = Object.fromEntries(Object.entries(escolhas).filter(([, c]) => c !== 'create')) as Record<string, PackageChoice>;
      setResultado(await api.importPackage(arquivo, enviadas));
      setRelatorio(null);
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  };

  const opcoes = (status: string) => (status === 'conflict'
    ? (['copy', 'replace', 'skip'] as const) : (['create', 'skip'] as const))
    .map((v) => ({ value: v, label: t(`telas.pacotes.escolha.${v}`) }));

  return (
    <Stack gap="sm" mt="lg">
      <Title order={2}>{t('telas.pacotes.titulo')}</Title>
      <Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.pacotes.lead')}</Text>
      <Group gap="xs">
        <FileButton onChange={(f) => void analisar(f)} accept=".zip,application/zip">
          {(p) => <Button {...p} size="xs" variant="default" loading={busy && !relatorio} data-testid="open-import">{t('telas.pacotes.importar')}</Button>}
        </FileButton>
        <Button size="xs" variant="default" data-testid="open-export" onClick={() => setExportar(true)}>{t('telas.pacotes.exportar')}</Button>
      </Group>
      {error !== null && !relatorio && <Text size="sm" role="alert">{problemMessage(error, t)}</Text>}
      {resultado && (
        <Text size="sm" role="status" data-testid="import-result">
          {t('telas.pacotes.resultado', {
            criados: resultado.created.length + Object.keys(resultado.copies).length, substituidos: resultado.replaced.length,
            ignorados: resultado.skipped.length, datasets: resultado.datasetsCreated.length, arquivos: resultado.assetsCreated.length,
          })}
        </Text>
      )}

      <Dialogo opened={relatorio !== null} onClose={() => setRelatorio(null)} title={t('telas.pacotes.relatorio')} size="lg">
        {relatorio && (
          <Stack gap="sm" data-testid="import-report">
            <Text size="sm" ff="monospace">{arquivo?.name}</Text>
            <Text size="xs" style={{ color: chrome.dimmed }}>
              {t('telas.pacotes.origem', { versao: relatorio.editorVersion || '—' })}
            </Text>
            <Table verticalSpacing={4} data-testid="import-dashboards">
              <Table.Thead><Table.Tr>
                <Table.Th>{t('telas.pacotes.painel')}</Table.Th><Table.Th>{t('telas.pacotes.situacao')}</Table.Th><Table.Th>{t('telas.pacotes.acao')}</Table.Th>
              </Table.Tr></Table.Thead>
              <Table.Tbody>
                {relatorio.dashboards.map((d) => (
                  <Table.Tr key={d.id} data-import-dashboard={d.id}>
                    <Table.Td>{d.name}</Table.Td>
                    <Table.Td>{d.status === 'conflict' ? t('telas.pacotes.conflito', { nome: d.existingName ?? d.id }) : t('telas.pacotes.novo')}</Table.Td>
                    <Table.Td>
                      <Select size="xs" allowDeselect={false} aria-label={t('telas.pacotes.acao-para', { nome: d.name })}
                        data-testid={`import-choice-${d.id}`} data={opcoes(d.status)} value={escolhas[d.id] ?? null}
                        onChange={(v) => v && setEscolhas((e) => ({ ...e, [d.id]: v as PackageChoice | 'create' }))} />
                    </Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
            {relatorio.datasets.length > 0 && (<>
              <Text size="sm" fw={600}>{t('telas.pacotes.datasets')}</Text>
              <List size="sm" data-testid="import-datasets">
                {relatorio.datasets.map((d) => (
                  <List.Item key={d.key}>
                    {t(`telas.pacotes.dataset.${d.status}`, { chave: d.key })}
                    {d.connectionMissing && ` ${t('telas.pacotes.conexao-ausente', { conexao: d.connection ?? '' })}`}
                  </List.Item>
                ))}
              </List>
            </>)}
            {relatorio.missingDatasets.length > 0 && (<>
              <Text size="sm" fw={600}>{t('telas.pacotes.datasets-ausentes')}</Text>
              <List size="sm" data-testid="import-missing">{relatorio.missingDatasets.map((k) => <List.Item key={k}>{k}</List.Item>)}</List>
            </>)}
            <Text size="sm">
              {t('telas.pacotes.arquivos', {
                n: relatorio.assets.length, novos: relatorio.assets.filter((a) => a.status === 'new').length,
                iguais: relatorio.assets.filter((a) => a.status === 'same').length, renomeados: relatorio.assets.filter((a) => a.status === 'renamed').length,
              })}
            </Text>
            <Text size="sm" data-testid="import-migrations">{t('telas.pacotes.migracoes', { n: relatorio.migrations })}</Text>
            {error !== null && <Text size="sm" role="alert">{problemMessage(error, t)}</Text>}
            <Group justify="flex-end">
              <Button size="xs" variant="default" onClick={() => setRelatorio(null)}>{t('editor.cancelar')}</Button>
              <Button size="xs" color={strong} autoContrast loading={busy} data-testid="import-confirm" onClick={() => void importar()}>
                {t('telas.pacotes.confirmar')}
              </Button>
            </Group>
          </Stack>
        )}
      </Dialogo>
      <Exportar opened={exportar} onClose={() => setExportar(false)} />
    </Stack>
  );
}

/** Diálogo de exportação: marca os painéis e baixa o ZIP. */
function Exportar({ opened, onClose }: { opened: boolean; onClose: () => void }) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const [lista, setLista] = useState<DashboardSummary[] | null>(null);
  const [marcados, setMarcados] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  useEffect(() => {
    if (!opened) return undefined;
    const c = new AbortController();
    setMarcados([]);
    setError(null);
    api.listDashboards({ signal: c.signal }).then((l) => { if (!c.signal.aborted) setLista(l); }, (e) => { if (!c.signal.aborted) setError(e); });
    return () => c.abort();
  }, [api, opened]);

  const baixar = async () => {
    setBusy(true);
    setError(null);
    try {
      const { fileName, content } = await api.exportPackage(marcados);
      const url = URL.createObjectURL(content);
      const a = document.createElement('a');
      a.href = url;
      a.download = fileName;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 0);
      onClose();
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialogo opened={opened} onClose={onClose} title={t('telas.pacotes.exportar')}>
      <Stack gap="sm" data-testid="export-dialog">
        <Text size="sm">{t('telas.pacotes.exportar-explica')}</Text>
        <Checkbox.Group value={marcados} onChange={setMarcados} label={t('telas.pacotes.paineis')}>
          <Stack gap={4} mt={4}>
            {(lista ?? []).map((d) => <Checkbox key={d.id} value={d.id} label={d.name} />)}
          </Stack>
        </Checkbox.Group>
        {error !== null && <Text size="sm" role="alert">{problemMessage(error, t)}</Text>}
        <Group justify="flex-end">
          <Button size="xs" variant="default" onClick={onClose}>{t('editor.cancelar')}</Button>
          <Button size="xs" color={strong} autoContrast loading={busy} disabled={marcados.length === 0} data-testid="export-confirm"
            onClick={() => void baixar()}>{t('telas.pacotes.baixar')}</Button>
        </Group>
      </Stack>
    </Dialogo>
  );
}
