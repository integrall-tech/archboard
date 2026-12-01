// Conexões SQL do tenant (tarefa 7.3; RFC-002, seção 5). Gravar é também o teste: o núcleo conecta e, em
// PostgreSQL com `data.require-readonly-user`, recusa o usuário com privilégio de escrita e diz qual. A senha
// vai só na gravação, cifrada no servidor, e nunca volta: em branco, mantém a gravada.
import { useState } from 'react';
import { Badge, Button, Group, PasswordInput, Stack, Table, Text, TextInput, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { ConnectionInfo } from '../api/tipos';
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
          {['chave', 'url', 'usuario', 'banco', 'alterada'].map((c) => <Table.Th key={c}>{t(`telas.conexoes.coluna.${c}`)}</Table.Th>)}
          <Table.Th>{t('telas.acoes')}</Table.Th>
        </Table.Tr></Table.Thead>
        <Table.Tbody>
          {connections.length === 0 && <Table.Tr><Table.Td colSpan={6}><Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.conexoes.vazio')}</Text></Table.Td></Table.Tr>}
          {connections.map((c) => (
            <Table.Tr key={c.key} data-connection={c.key}>
              <Table.Td style={{ fontFamily: 'monospace' }}>{c.key}</Table.Td>
              <Table.Td style={{ fontFamily: 'monospace', wordBreak: 'break-all' }}>{c.jdbcUrl}</Table.Td>
              <Table.Td>{c.username ?? '—'}{c.hasSecret && <Badge tt="none" ml={6} size="xs" variant="default" styles={{ root: { background: chrome.hover, color: chrome.text } }}>{t('telas.conexoes.com-senha')}</Badge>}</Table.Td>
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
  onSave: (key: string, body: { jdbcUrl: string; username: string; password?: string }) => Promise<void>;
  onCancel: () => void;
}) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const chrome = useChrome();
  const [key, setKey] = useState(initial?.key ?? '');
  const [jdbcUrl, setUrl] = useState(initial?.jdbcUrl ?? 'jdbc:postgresql://');
  const [username, setUsername] = useState(initial?.username ?? '');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  // A senha vai no campo próprio, para ser cifrada: o núcleo recusa a URL que a carrega.
  const urlError = /password=/i.test(jdbcUrl) ? t('telas.conexoes.senha-na-url') : null;

  return (
    <Stack gap="xs" p="sm" data-testid="connection-form" style={{ border: `1px solid ${chrome.border}`, borderRadius: 8 }}>
      <Title order={6}>{initial ? t('telas.conexoes.editar', { key: initial.key }) : t('telas.conexoes.nova')}</Title>
      <TextInput size="xs" label={t('telas.conexoes.coluna.chave')} required disabled={!!initial} value={key} onChange={(e) => setKey(e.currentTarget.value.trim())} />
      <TextInput size="xs" label={t('telas.conexoes.coluna.url')} required value={jdbcUrl} error={urlError} onChange={(e) => setUrl(e.currentTarget.value.trim())} />
      <Group grow>
        <TextInput size="xs" label={t('telas.conexoes.coluna.usuario')} required value={username} onChange={(e) => setUsername(e.currentTarget.value)} />
        <PasswordInput size="xs" label={t('telas.conexoes.senha')} autoComplete="new-password" value={password}
          description={initial?.hasSecret ? t('telas.conexoes.senha-manter') : undefined} onChange={(e) => setPassword(e.currentTarget.value)}
          visibilityToggleButtonProps={{ 'aria-label': t('telas.conexoes.mostrar-senha') }} />
      </Group>
      <Text size="xs" c="dimmed">{t('telas.conexoes.teste-dica')}</Text>
      <Erro error={error} />
      <Group justify="flex-end">
        <Button size="xs" variant="default" onClick={onCancel}>{t('editor.cancelar')}</Button>
        <Button size="xs" color={strong} autoContrast loading={busy} data-testid="save-connection"
          disabled={!key || !jdbcUrl.startsWith('jdbc:') || !username || urlError !== null}
          onClick={async () => {
            setBusy(true);
            setError(null);
            try { await onSave(key, { jdbcUrl, username, ...(password ? { password } : {}) }); } catch (e) { setError(e); } finally { setBusy(false); }
          }}>{t('telas.conexoes.testar-gravar')}</Button>
      </Group>
    </Stack>
  );
}
