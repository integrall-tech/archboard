// "Usuários e papéis", só leitura (ADR-027, item 6): o escopo de quem está usando, como o servidor o resolveu, e os
// papéis que o ArchBoard reconhece com o que cada um permite. Os usuários são do provedor de identidade ou do
// hospedeiro; o ArchBoard não os cadastra nem guarda senha.
import { useEffect, useState } from 'react';
import { Badge, Center, Group, Loader, Stack, Table, Text, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { MeInfo } from '../api/tipos';
import { useChrome } from './useChrome';

type Load = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; me: MeInfo };

export function UserRoles() {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  useEffect(() => {
    const c = new AbortController();
    api.getMe({ signal: c.signal }).then((me) => { if (!c.signal.aborted) setLoad({ status: 'ready', me }); },
      (error) => { if (!c.signal.aborted) setLoad({ status: 'error', error }); });
    return () => c.abort();
  }, [api]);

  const selo = { root: { background: chrome.hover, color: chrome.text } };
  let body;
  if (load.status === 'loading') body = <Center p="xl"><Loader size="sm" aria-label={t('telas.carregando')} /></Center>;
  else if (load.status === 'error') body = <Text size="sm" role="alert">{problemMessage(load.error, t)}</Text>;
  else {
    const me = load.me;
    const atributos = Object.entries(me.attributes);
    body = (
      <Stack gap="md">
        <Table data-testid="me" variant="vertical" withTableBorder>
          <Table.Tbody>
            <Table.Tr><Table.Th w={180}>{t('telas.papeis.usuario')}</Table.Th><Table.Td>{me.userId}</Table.Td></Table.Tr>
            <Table.Tr><Table.Th>{t('telas.papeis.tenant')}</Table.Th><Table.Td>{me.tenantId}</Table.Td></Table.Tr>
            <Table.Tr><Table.Th>{t('telas.papeis.seus-papeis')}</Table.Th><Table.Td>
              <Group gap={4}>
                {me.roles.length === 0 && <Text size="sm">{t('telas.papeis.nenhum')}</Text>}
                {me.roles.map((r) => <Badge key={r} tt="none" variant="default" styles={selo}>{r}</Badge>)}
              </Group>
            </Table.Td></Table.Tr>
            {me.unrecognizedRoles.length > 0 && (
              <Table.Tr><Table.Th>{t('telas.papeis.outros')}</Table.Th><Table.Td>
                <Text size="sm" style={{ color: chrome.dimmed }}>{me.unrecognizedRoles.join(', ')}</Text>
              </Table.Td></Table.Tr>
            )}
            <Table.Tr><Table.Th>{t('telas.papeis.atributos')}</Table.Th><Table.Td>
              {atributos.length === 0 ? <Text size="sm">{t('telas.papeis.nenhum')}</Text>
                : <Text size="sm" ff="monospace">{atributos.map(([k, v]) => `${k} = ${typeof v === 'string' ? v : JSON.stringify(v)}`).join(' · ')}</Text>}
            </Table.Td></Table.Tr>
          </Table.Tbody>
        </Table>
        <Title order={3}>{t('telas.papeis.reconhecidos')}</Title>
        <Table data-testid="roles-table" withTableBorder>
          <Table.Thead><Table.Tr><Table.Th>{t('telas.papeis.papel')}</Table.Th><Table.Th>{t('telas.papeis.permite')}</Table.Th><Table.Th>{t('telas.papeis.voce')}</Table.Th></Table.Tr></Table.Thead>
          <Table.Tbody>
            {me.recognizedRoles.map((r) => (
              <Table.Tr key={r} data-role={r}>
                <Table.Td><Text size="sm" ff="monospace">{r}</Text></Table.Td>
                <Table.Td><Text size="sm">{t(`telas.papeis.descricao.${r}`)}</Text></Table.Td>
                <Table.Td>{me.roles.includes(r) ? t('telas.papeis.sim') : '—'}</Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </Stack>
    );
  }
  return (
    <Stack data-screen="users-roles" data-state={load.status} gap="sm" p="md" style={{ ['--mantine-color-dimmed' as string]: chrome.dimmed }}>
      <Title order={2}>{t('telas.papeis.titulo')}</Title>
      <Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.papeis.lead')}</Text>
      {body}
    </Stack>
  );
}
