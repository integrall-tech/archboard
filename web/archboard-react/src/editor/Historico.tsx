// Histórico do painel (tarefas 6.1 e 6.4; RFC-004, seção 3): versões nomeadas do rascunho, com
// restauração, e publicações, com reversão para uma anterior. Restaurar troca o rascunho; reverter só
// reativa a publicação, sem mexer no rascunho. As duas ações pedem confirmação na própria linha.
import { useCallback, useEffect, useState } from 'react';
import { Badge, Button, Group, Loader, Stack, Tabs, Text, TextInput } from '@mantine/core';
import { Dialogo } from '../telas/Dialogo';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import { UnsavedDraftError } from './salvamento';
import type { DashboardDraft, DashboardVersionInfo, ReleaseSummary, ReleaseTarget } from '../api/tipos';
import type { ThemeTokens } from '../contrato/widget';
import { DANGER, useStrongColor } from './cores';
import { LinksDeExibicao, type DisplayUrlBuilder } from './LinksDeExibicao';

interface Props {
  opened: boolean;
  onClose: () => void;
  dashboardId: string;
  activeReleaseId: string | null;
  chrome: ThemeTokens;
  /** Grava o rascunho antes de criar a versão. */
  saveNow: () => Promise<void>;
  /** Rascunho restaurado: o editor recarrega o documento. */
  onRestored: (draft: DashboardDraft) => void;
  /** Publicação reativada. */
  onReverted: (draft: DashboardDraft) => void;
  /** Endereço do telão com o token (prop `displayUrl` do editor). */
  displayUrl?: DisplayUrlBuilder;
}

type Lists = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; versions: DashboardVersionInfo[]; releases: ReleaseSummary[] };

export function targetText(t: ReleaseTarget, any: string): string {
  return [t.slot, t.role, t.userId].map((x) => x || any).join(' · ');
}

export function Historico({ opened, onClose, dashboardId, activeReleaseId, chrome, saveNow, onRestored, onReverted, displayUrl }: Props) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const [lists, setLists] = useState<Lists>({ status: 'loading' });
  const [label, setLabel] = useState('');
  const [confirm, setConfirm] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  // Publicação cujos links de exibição estão abertos (ADR-024, item 6).
  const [links, setLinks] = useState<{ id: string; number: number } | null>(null);
  const date = (iso: string) => new Date(iso).toLocaleString(i18n.locale);

  const load = useCallback(async () => {
    setLists({ status: 'loading' });
    try {
      const [versions, releases] = await Promise.all([api.listVersions(dashboardId), api.listReleases(dashboardId)]);
      setLists({ status: 'ready', versions: [...versions].sort((a, b) => b.number - a.number), releases: [...releases].sort((a, b) => b.number - a.number) });
    } catch (e) {
      setLists({ status: 'error', error: e });
    }
  }, [api, dashboardId]);
  useEffect(() => { if (opened) { setConfirm(null); setError(null); void load(); } }, [opened, load]);

  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    setError(null);
    try { await action(); setConfirm(null); await load(); } catch (e) { setError(e); } finally { setBusy(false); }
  };

  return (
    <Dialogo opened={opened} onClose={onClose} title={t('editor.historico.titulo')} size="lg">
      <Stack gap="sm" data-testid="history">
        {error !== null && <Text size="sm" role="alert">{(error instanceof UnsavedDraftError ? t('editor.nao-gravado') : problemMessage(error, t))}</Text>}
        {lists.status === 'loading' && <Loader size="sm" aria-label={t('editor.historico.carregando')} />}
        {lists.status === 'error' && <Text size="sm" role="alert">{problemMessage(lists.error, t)}</Text>}
        {lists.status === 'ready' && (
          <Tabs defaultValue="versions">
            <Tabs.List>
              <Tabs.Tab value="versions">{t('editor.historico.versoes')}</Tabs.Tab>
              <Tabs.Tab value="releases">{t('editor.historico.publicacoes')}</Tabs.Tab>
            </Tabs.List>
            <Tabs.Panel value="versions" pt="sm">
              <Stack gap="xs" data-testid="versions">
                <Group gap="xs" align="flex-end">
                  <TextInput size="xs" style={{ flex: 1 }} label={t('editor.historico.nome-versao')} value={label}
                    onChange={(e) => setLabel(e.currentTarget.value)} />
                  <Button size="xs" color={strong} autoContrast loading={busy} data-testid="create-version"
                    onClick={() => void run(async () => { await saveNow(); await api.createVersion(dashboardId, label.trim() || undefined); setLabel(''); })}>
                    {t('editor.historico.salvar-versao')}
                  </Button>
                </Group>
                {lists.versions.length === 0 && <Text size="sm" c="dimmed">{t('editor.historico.sem-versoes')}</Text>}
                {lists.versions.map((v) => (
                  <Group key={v.id} justify="space-between" wrap="nowrap" data-version={v.number}>
                    <div>
                      <Text size="sm" fw={600}>{t('editor.historico.versao', { n: v.number })}{v.label ? ` · ${v.label}` : ''}</Text>
                      <Text size="xs" c="dimmed">{date(v.createdAt)} · {v.createdBy}</Text>
                    </div>
                    {confirm === `v${v.number}`
                      ? <Group gap={4}>
                          <Button size="compact-xs" color={DANGER} loading={busy}
                            onClick={() => void run(async () => { await saveNow(); onRestored(await api.restoreVersion(dashboardId, v.number)); })}>
                            {t('editor.historico.confirmar-restauracao')}
                          </Button>
                          <Button size="compact-xs" variant="default" onClick={() => setConfirm(null)}>{t('editor.cancelar')}</Button>
                        </Group>
                      : <Button size="compact-xs" variant="light" onClick={() => setConfirm(`v${v.number}`)}
                          aria-label={t('editor.historico.restaurar-n', { n: v.number })}>{t('editor.historico.restaurar')}</Button>}
                  </Group>
                ))}
              </Stack>
            </Tabs.Panel>
            <Tabs.Panel value="releases" pt="sm">
              <Stack gap="xs" data-testid="releases">
                {lists.releases.length === 0 && <Text size="sm" c="dimmed">{t('editor.historico.sem-publicacoes')}</Text>}
                {lists.releases.map((r) => (
                  <Group key={r.id} justify="space-between" wrap="nowrap" data-release={r.number}>
                    <div>
                      <Text component="div" size="sm" fw={600}>
                        {t('editor.historico.publicacao', { n: r.number })}
                        {r.id === activeReleaseId && <Badge ml="xs" size="xs" variant="light">{t('editor.historico.ativa')}</Badge>}
                      </Text>
                      <Text size="xs" c="dimmed">{date(r.publishedAt)} · {r.publishedBy}</Text>
                      {r.targets.map((x, i) => <Text key={i} size="xs" c="dimmed">{targetText(x, t('editor.publicar.qualquer'))}</Text>)}
                    </div>
                    <Group gap={4} wrap="nowrap">
                    <Button size="compact-xs" variant="default" data-testid={`display-links-${r.number}`}
                      onClick={() => setLinks({ id: r.id, number: r.number })}
                      aria-label={t('editor.historico.links-n', { n: r.number })}>{t('editor.historico.links')}</Button>
                    {r.id !== activeReleaseId && (confirm === r.id
                      ? <Group gap={4}>
                          <Button size="compact-xs" color={DANGER} loading={busy}
                            onClick={() => void run(async () => { onReverted(await api.revertRelease(dashboardId, r.id)); })}>
                            {t('editor.historico.confirmar-reversao')}
                          </Button>
                          <Button size="compact-xs" variant="default" onClick={() => setConfirm(null)}>{t('editor.cancelar')}</Button>
                        </Group>
                      : <Button size="compact-xs" variant="light" onClick={() => setConfirm(r.id)}
                          aria-label={t('editor.historico.reverter-n', { n: r.number })}>{t('editor.historico.reverter')}</Button>)}
                    </Group>
                  </Group>
                ))}
              </Stack>
            </Tabs.Panel>
          </Tabs>
        )}
      </Stack>
      {links && <LinksDeExibicao opened onClose={() => setLinks(null)} dashboardId={dashboardId} release={links} displayUrl={displayUrl} />}
    </Dialogo>
  );
}
