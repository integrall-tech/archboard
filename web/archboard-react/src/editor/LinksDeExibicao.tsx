// Gestão dos links de exibição de uma publicação (ADR-024, item 6; pacote add-free-canvas, tarefa 5.4).
// Quem pode publicar cria, lista e revoga. O link completo aparece uma única vez, logo depois de criado; a
// lista mostra nome, escopo, validade, criação, último uso e estado, nunca o token.
import { useCallback, useEffect, useState } from 'react';
import { ActionIcon, Alert, Badge, Button, CopyButton, Group, Loader, NumberInput, Stack, Text, TextInput, Title } from '@mantine/core';
import { Dialogo } from '../telas/Dialogo';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { CreatedDisplayLink, DisplayLinkInfo } from '../api/tipos';
import { DANGER, useStrongColor } from './cores';

/** Validade sugerida no formulário; o teto é do tenant (`display.token-max-days`) e o servidor confere. */
export const VALIDADE_SUGERIDA_DIAS = 30;

/** Monta o endereço do telão com o token no fragmento. Sem a função, o editor mostra só o fragmento. */
export type DisplayUrlBuilder = (token: string) => string;

interface Props {
  opened: boolean;
  onClose: () => void;
  dashboardId: string;
  release: { id: string; number: number };
  displayUrl?: DisplayUrlBuilder;
}

interface Atributo { chave: string; valor: string }

/** Valor digitado no tipo provável: número, booleano ou texto (escopo como `vendedorId = 42`). */
export function valorDoAtributo(texto: string): unknown {
  const v = texto.trim();
  if (/^-?\d+(\.\d+)?$/.test(v)) return Number(v);
  if (v === 'true' || v === 'false') return v === 'true';
  return v;
}

/** Escopo do link em texto curto: `vendedorId = 42 · filial = mga`. */
export function escopoEmTexto(attributes: Record<string, unknown>): string {
  return Object.entries(attributes).map(([k, v]) => `${k} = ${Array.isArray(v) ? v.join(', ') : String(v)}`).join(' · ');
}

type Lista = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; links: DisplayLinkInfo[] };

export function LinksDeExibicao({ opened, onClose, dashboardId, release, displayUrl }: Props) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const [lista, setLista] = useState<Lista>({ status: 'loading' });
  const [nome, setNome] = useState('');
  const [dias, setDias] = useState<number | string>(VALIDADE_SUGERIDA_DIAS);
  const [atributos, setAtributos] = useState<Atributo[]>([]);
  const [criado, setCriado] = useState<CreatedDisplayLink | null>(null);
  const [confirmar, setConfirmar] = useState<string | null>(null);
  const [ocupado, setOcupado] = useState(false);
  const [erro, setErro] = useState<unknown>(null);
  const data = (iso: string | null | undefined) => (iso ? new Date(iso).toLocaleString(i18n.locale) : '—');

  const carregar = useCallback(async () => {
    setLista({ status: 'loading' });
    try {
      setLista({ status: 'ready', links: await api.listDisplayLinks(dashboardId, release.id) });
    } catch (e) {
      setLista({ status: 'error', error: e });
    }
  }, [api, dashboardId, release.id]);

  useEffect(() => {
    if (!opened) return;
    // O token mostrado some ao fechar: não volta a aparecer.
    setCriado(null); setConfirmar(null); setErro(null); setNome(''); setDias(VALIDADE_SUGERIDA_DIAS); setAtributos([]);
    void carregar();
  }, [opened, carregar]);

  const executar = async (acao: () => Promise<void>) => {
    setOcupado(true);
    setErro(null);
    try { await acao(); await carregar(); } catch (e) { setErro(e); } finally { setOcupado(false); }
  };

  const criar = () => executar(async () => {
    const attributes = Object.fromEntries(atributos.filter((a) => a.chave.trim()).map((a) => [a.chave.trim(), valorDoAtributo(a.valor)]));
    const novo = await api.createDisplayLink(dashboardId, release.id, { name: nome.trim(), validityDays: Number(dias), attributes });
    setCriado(novo);
    setNome(''); setAtributos([]);
  });

  const endereco = criado ? (displayUrl ? displayUrl(criado.token) : `#t=${criado.token}`) : '';
  const corDoEstado = { ACTIVE: 'teal', REVOKED: 'gray', EXPIRED: 'orange' } as const;

  return (
    <Dialogo opened={opened} onClose={onClose} title={t('editor.links.titulo', { n: release.number })} size="xl">
      <Stack gap="md" data-testid="display-links">
        {erro !== null && <Text size="sm" role="alert">{problemMessage(erro, t)}</Text>}

        {criado && (
          <Alert color="teal" title={t('editor.links.criado')} data-testid="display-link-created">
            <Stack gap="xs">
              <Text size="sm">{t(displayUrl ? 'editor.links.criado-aviso' : 'editor.links.criado-aviso-fragmento')}</Text>
              <Group gap="xs" wrap="nowrap">
                <TextInput size="xs" readOnly value={endereco} style={{ flex: 1 }} aria-label={t('editor.links.endereco')}
                  data-testid="display-link-url" onFocus={(e) => e.currentTarget.select()} />
                <CopyButton value={endereco}>
                  {({ copied, copy }) => (
                    <Button size="xs" variant="default" onClick={copy}>{copied ? t('editor.links.copiado') : t('editor.links.copiar')}</Button>
                  )}
                </CopyButton>
              </Group>
            </Stack>
          </Alert>
        )}

        <Stack gap="xs" data-testid="display-link-form">
          <Title order={4}>{t('editor.links.novo')}</Title>
          <Group gap="xs" align="flex-end" wrap="nowrap">
            <TextInput size="xs" style={{ flex: 2 }} label={t('editor.links.nome')} placeholder={t('editor.links.nome-exemplo')}
              value={nome} onChange={(e) => setNome(e.currentTarget.value)} maxLength={100} />
            <NumberInput size="xs" style={{ flex: 1 }} label={t('editor.links.validade')} min={1} allowDecimal={false}
              value={dias} onChange={setDias} />
          </Group>
          <Text size="xs" c="dimmed">{t('editor.links.escopo-ajuda')}</Text>
          {atributos.map((a, i) => (
            <Group key={i} gap="xs" align="flex-end" wrap="nowrap" data-attribute={i}>
              <TextInput size="xs" style={{ flex: 1 }} label={t('editor.links.atributo')} placeholder="vendedorId" value={a.chave}
                onChange={(e) => { const v = e.currentTarget.value; setAtributos((l) => l.map((x, j) => (j === i ? { ...x, chave: v } : x))); }} />
              <TextInput size="xs" style={{ flex: 1 }} label={t('editor.links.valor')} placeholder="42" value={a.valor}
                onChange={(e) => { const v = e.currentTarget.value; setAtributos((l) => l.map((x, j) => (j === i ? { ...x, valor: v } : x))); }} />
              <ActionIcon size="lg" variant="default" aria-label={t('editor.links.remover-atributo', { n: i + 1 })}
                onClick={() => setAtributos((l) => l.filter((_, j) => j !== i))}>×</ActionIcon>
            </Group>
          ))}
          <Group gap="xs">
            <Button size="xs" variant="default" onClick={() => setAtributos((l) => [...l, { chave: '', valor: '' }])}>{t('editor.links.adicionar-atributo')}</Button>
            <Button size="xs" color={strong} autoContrast loading={ocupado} disabled={!nome.trim() || dias === ''} data-testid="create-display-link"
              onClick={() => void criar()}>{t('editor.links.criar')}</Button>
          </Group>
        </Stack>

        <Stack gap="xs">
          <Title order={4}>{t('editor.links.existentes')}</Title>
          {lista.status === 'loading' && <Loader size="sm" aria-label={t('editor.links.carregando')} />}
          {lista.status === 'error' && <Text size="sm" role="alert">{problemMessage(lista.error, t)}</Text>}
          {lista.status === 'ready' && lista.links.length === 0 && <Text size="sm" c="dimmed">{t('editor.links.nenhum')}</Text>}
          {lista.status === 'ready' && lista.links.map((l) => (
            <Group key={l.id} justify="space-between" wrap="nowrap" data-display-link={l.id} data-status={l.status}>
              <div>
                <Text component="div" size="sm" fw={600}>
                  {l.name}
                  <Badge ml="xs" size="xs" variant="light" color={corDoEstado[l.status]} tt="none">{t(`editor.links.estado.${l.status}`)}</Badge>
                </Text>
                <Text size="xs" c="dimmed">{t('editor.links.escopo')}: {Object.keys(l.attributes).length ? escopoEmTexto(l.attributes) : t('editor.links.sem-escopo')}</Text>
                <Text size="xs" c="dimmed">{t('editor.links.valido-ate', { data: data(l.expiresAt) })} · {t('editor.links.criado-por', { data: data(l.createdAt), autor: l.createdBy })}</Text>
                <Text size="xs" c="dimmed">{t('editor.links.ultimo-uso', { data: data(l.lastUsedAt) })}</Text>
              </div>
              {l.status === 'ACTIVE' && (confirmar === l.id
                ? <Group gap={4} wrap="nowrap">
                    <Button size="compact-xs" color={DANGER} loading={ocupado}
                      onClick={() => void executar(async () => { await api.revokeDisplayLink(dashboardId, release.id, l.id); setConfirmar(null); })}>
                      {t('editor.links.confirmar-revogacao')}
                    </Button>
                    <Button size="compact-xs" variant="default" onClick={() => setConfirmar(null)}>{t('editor.cancelar')}</Button>
                  </Group>
                : <Button size="compact-xs" variant="default" onClick={() => setConfirmar(l.id)}
                    aria-label={t('editor.links.revogar-n', { nome: l.name })}>{t('editor.links.revogar')}</Button>)}
            </Group>
          ))}
        </Stack>
      </Stack>
    </Dialogo>
  );
}
