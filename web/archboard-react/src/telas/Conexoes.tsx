// Conexões do tenant (RFC-002, seção 5; ADR-025): banco (JDBC), API (HTTP) e tempo real (WebSocket, MQTT).
// JDBC: gravar é também o teste; o núcleo conecta e, em PostgreSQL com `data.require-readonly-user`, recusa o
// usuário com privilégio de escrita. HTTP, WebSocket e MQTT: o host precisa estar nos hosts permitidos do tenant.
// O segredo (senha ou valor do cabeçalho) vai só na gravação, cifrado no servidor, e nunca volta: em branco,
// mantém o gravado.
import { useState } from 'react';
import { Badge, Button, Group, PasswordInput, SegmentedControl, Stack, Table, Text, TextInput, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { ConnectionInfo, ConnectionKind, ConnectionRequest } from '../api/tipos';
import { useStrongColor } from '../editor/cores';
import { Erro } from './Erro';
import { useChrome } from './useChrome';

interface Props {
  connections: ConnectionInfo[];
  /** Recarrega a lista depois de gravar ou excluir. */
  onChanged: () => Promise<void>;
}

export function Conexoes({ connections, onChanged }: Props) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const [editing, setEditing] = useState<ConnectionInfo | 'new' | null>(null);
  const [confirm, setConfirm] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  const date = (iso: string) => new Date(iso).toLocaleString(i18n.locale, { dateStyle: 'short', timeStyle: 'short' });

  return (
    <Stack gap="sm" data-testid="connections">
      <Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.conexoes.lead')}</Text>
      <Group justify="flex-end">
        <Button size="xs" variant="default" data-testid="new-connection" onClick={() => setEditing('new')}>{t('telas.conexoes.nova')}</Button>
      </Group>
      {editing !== null && (
        <FormConexao initial={editing === 'new' ? undefined : editing} onCancel={() => setEditing(null)}
          onSave={async (key, body) => { await api.saveConnection(key, body); setEditing(null); await onChanged(); }} />
      )}
      <Erro error={error} />
      <Table data-testid="connections-table" verticalSpacing="xs">
        <Table.Thead><Table.Tr>
          {['chave', 'tipo', 'endereco', 'usuario', 'banco', 'alterada'].map((c) => <Table.Th key={c}>{t(`telas.conexoes.coluna.${c}`)}</Table.Th>)}
          <Table.Th>{t('telas.acoes')}</Table.Th>
        </Table.Tr></Table.Thead>
        <Table.Tbody>
          {connections.length === 0 && <Table.Tr><Table.Td colSpan={7}><Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.conexoes.vazio')}</Text></Table.Td></Table.Tr>}
          {connections.map((c) => (
            <Table.Tr key={c.key} data-connection={c.key}>
              <Table.Td style={{ fontFamily: 'monospace' }}>{c.key}</Table.Td>
              <Table.Td><Badge tt="none" size="sm" variant="default" styles={{ root: { background: chrome.hover, color: chrome.text } }}>{c.kind}</Badge></Table.Td>
              <Table.Td style={{ fontFamily: 'monospace', wordBreak: 'break-all' }}>{c.url}</Table.Td>
              <Table.Td>{c.username ?? '—'}{c.hasSecret && <Badge tt="none" ml={6} size="xs" variant="default" styles={{ root: { background: chrome.hover, color: chrome.text } }}>{t('telas.conexoes.com-segredo')}</Badge>}</Table.Td>
              <Table.Td>{c.dialect ?? '—'}</Table.Td>
              <Table.Td style={{ whiteSpace: 'nowrap' }}>{date(c.updatedAt)} · {c.updatedBy}</Table.Td>
              <Table.Td>
                {confirm === c.key
                  ? <Group gap={4} wrap="nowrap">
                      <Button size="compact-xs" color="red.9" onClick={async () => {
                        setError(null);
                        try { await api.deleteConnection(c.key); setConfirm(null); await onChanged(); } catch (e) { setError(e); }
                      }}>{t('telas.paineis.confirmar-exclusao')}</Button>
                      <Button size="compact-xs" variant="default" onClick={() => setConfirm(null)}>{t('editor.cancelar')}</Button>
                    </Group>
                  : <Group gap={4} wrap="nowrap">
                      <Button size="compact-xs" variant="default" aria-label={t('telas.conexoes.editar-de', { key: c.key })} onClick={() => setEditing(c)}>{t('telas.editar')}</Button>
                      <Button size="compact-xs" variant="default" aria-label={t('telas.conexoes.excluir-de', { key: c.key })} onClick={() => setConfirm(c.key)}>{t('telas.paineis.excluir')}</Button>
                    </Group>}
              </Table.Td>
            </Table.Tr>
          ))}
        </Table.Tbody>
      </Table>
    </Stack>
  );
}

function FormConexao({ initial, onSave, onCancel }: {
  initial?: ConnectionInfo;
  onSave: (key: string, body: ConnectionRequest) => Promise<void>;
  onCancel: () => void;
}) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const chrome = useChrome();
  const [kind, setKind] = useState<ConnectionKind>(initial?.kind ?? 'jdbc');
  const [key, setKey] = useState(initial?.key ?? '');
  const [url, setUrl] = useState(initial?.url ?? EXEMPLO[initial?.kind ?? 'jdbc']);
  const [username, setUsername] = useState(initial?.username ?? '');
  const [secretName, setSecretName] = useState(initial?.secretName ?? 'Authorization');
  const [secret, setSecret] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const cabecalho = kind === 'http' || kind === 'websocket';
  // Conexão do assistente (ADR-026, adendo): só a URL do provedor e a chave.
  const llm = kind === 'llm';
  // O segredo vai no campo próprio, para ser cifrado: o núcleo recusa a URL que o carrega.
  const urlError = /password=|:\/\/[^/@]+:[^/@]+@/i.test(url) ? t('telas.conexoes.segredo-na-url') : null;
  const esquemaOk = kind === 'jdbc' ? url.startsWith('jdbc:') : ESQUEMAS[kind].some((s) => url.startsWith(`${s}://`));
  const trocarTipo = (k: ConnectionKind) => {
    setKind(k);
    // Troca o exemplo do endereço só se ainda for o exemplo de outro tipo.
    if (Object.values(EXEMPLO).includes(url)) setUrl(EXEMPLO[k]);
  };
  const salvar = async () => {
    const body: ConnectionRequest = { kind, url };
    if (kind === 'jdbc' || kind === 'mqtt') { if (username) body.username = username; }
    if (cabecalho) body.secretName = secretName;
    if (secret) body.secret = secret;
    await onSave(key, body);
  };

  return (
    <Stack gap="xs" p="sm" data-testid="connection-form" style={{ border: `1px solid ${chrome.border}`, borderRadius: 8 }}>
      <Title order={6}>{initial ? t('telas.conexoes.editar', { key: initial.key }) : t('telas.conexoes.nova')}</Title>
      <TextInput size="xs" label={t('telas.conexoes.coluna.chave')} required disabled={!!initial} value={key} onChange={(e) => setKey(e.currentTarget.value.trim())} />
      <Stack gap={2}>
        <Text size="xs" fw={500} id="tipo-de-conexao">{t('telas.conexoes.coluna.tipo')}</Text>
        <SegmentedControl size="xs" value={kind} onChange={(v) => trocarTipo(v as ConnectionKind)} aria-labelledby="tipo-de-conexao" data-testid="connection-kind"
          data={(['jdbc', 'http', 'websocket', 'mqtt', 'llm'] as const).map((k) => ({ value: k, label: t(`telas.conexoes.tipo.${k}`) }))} />
      </Stack>
      <TextInput size="xs" label={t(`telas.conexoes.endereco.${kind}`)} required value={url} error={urlError}
        onChange={(e) => setUrl(e.currentTarget.value.trim())} />
      <Group grow>
        {llm ? null : cabecalho
          ? <TextInput size="xs" label={t('telas.conexoes.cabecalho')} value={secretName} onChange={(e) => setSecretName(e.currentTarget.value.trim())} />
          : <TextInput size="xs" label={t('telas.conexoes.coluna.usuario')} required={kind === 'jdbc'} value={username} onChange={(e) => setUsername(e.currentTarget.value)} />}
        <PasswordInput size="xs" label={t(llm ? 'telas.conexoes.chave-do-provedor' : cabecalho ? 'telas.conexoes.valor-do-cabecalho' : 'telas.conexoes.senha')}
          required={llm && !(initial?.hasSecret && initial.kind === 'llm')} autoComplete="new-password" value={secret}
          description={initial?.hasSecret && initial.kind === kind ? t('telas.conexoes.segredo-manter') : undefined} onChange={(e) => setSecret(e.currentTarget.value)}
          visibilityToggleButtonProps={{ 'aria-label': t('telas.conexoes.mostrar-segredo') }} />
      </Group>
      <Text size="xs" c="dimmed">{t(kind === 'jdbc' ? 'telas.conexoes.teste-dica' : llm ? 'telas.conexoes.llm-dica' : 'telas.conexoes.saida-dica')}</Text>
      <Erro error={error} />
      <Group justify="flex-end">
        <Button size="xs" variant="default" onClick={onCancel}>{t('editor.cancelar')}</Button>
        <Button size="xs" color={strong} autoContrast loading={busy} data-testid="save-connection"
          disabled={!key || !esquemaOk || (kind === 'jdbc' && !username) || (cabecalho && !!secret && !secretName) || urlError !== null
            || (llm && !secret && !(initial?.hasSecret && initial.kind === 'llm'))}
          onClick={async () => {
            setBusy(true);
            setError(null);
            try { await salvar(); } catch (e) { setError(e); } finally { setBusy(false); }
          }}>{t(kind === 'jdbc' ? 'telas.conexoes.testar-gravar' : 'telas.conexoes.gravar')}</Button>
      </Group>
    </Stack>
  );
}

/** Esquemas de URL de cada tipo (ADR-025). */
const ESQUEMAS: Record<Exclude<ConnectionKind, 'jdbc'>, string[]> = {
  http: ['https', 'http'],
  websocket: ['wss', 'ws'],
  mqtt: ['ssl', 'mqtts', 'tcp', 'mqtt'],
  llm: ['https'],
};

/** Começo do endereço sugerido para cada tipo. */
const EXEMPLO: Record<ConnectionKind, string> = {
  jdbc: 'jdbc:postgresql://',
  http: 'https://',
  websocket: 'wss://',
  mqtt: 'ssl://',
  llm: 'https://openrouter.ai/api/v1',
};
