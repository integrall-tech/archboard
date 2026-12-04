// Galeria de templates (add-templates-packages-server, B.5; contrato de telas, `templates`): cartões com
// miniatura, modo, número de widgets e datasets ausentes no tenant. Aplicar cria um painel novo e mostra o
// relatório de datasets presentes e ausentes antes de abrir (RFC-004, seção 4).
import { useCallback, useEffect, useState } from 'react';
import { Badge, Button, Card, Center, Group, List, Loader, SimpleGrid, Stack, Text, Title } from '@mantine/core';
import { Dialogo } from './Dialogo';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { AppliedTemplate, TemplateSummary } from '../api/tipos';
import { useStrongColor } from '../editor/cores';
import { useChrome } from './useChrome';
import { SecaoDePacotes } from './Pacotes';

export interface TemplateGalleryProps {
  /** Abrir o painel criado (no editor do hospedeiro). */
  onOpen: (dashboardId: string) => void;
  /** Mostra a seção de pacotes (importar e exportar), como no protótipo; padrão, sim. */
  packages?: boolean;
}

type Load = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; list: TemplateSummary[] };

/** Miniatura lida pela API (com o token) e mostrada por URL `blob:`, liberada ao sair. */
function Miniatura({ template }: { template: TemplateSummary }) {
  const { api } = useArchBoard();
  const chrome = useChrome();
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    if (!template.thumbnail) return undefined;
    const c = new AbortController();
    let u: string | undefined;
    api.getTemplateThumbnail(template.id, { signal: c.signal })
      .then((b) => { if (!c.signal.aborted) { u = URL.createObjectURL(b); setUrl(u); } })
      .catch(() => {});
    return () => { c.abort(); if (u) URL.revokeObjectURL(u); };
  }, [api, template.id, template.thumbnail]);
  return (
    <div style={{ aspectRatio: '16 / 9', borderRadius: 6, overflow: 'hidden', background: chrome.surface, border: `1px solid ${chrome.border}` }}>
      {url && <img src={url} alt="" style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }} />}
    </div>
  );
}

export function TemplateGallery({ onOpen, packages = true }: TemplateGalleryProps) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const chrome = useChrome();
  const strong = useStrongColor();
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [applied, setApplied] = useState<AppliedTemplate | null>(null);
  const [confirm, setConfirm] = useState<TemplateSummary | null>(null);

  const reload = useCallback(async (signal?: AbortSignal) => {
    try {
      const list = await api.listTemplates({ signal });
      if (!signal?.aborted) setLoad({ status: 'ready', list });
    } catch (e) {
      if (!signal?.aborted) setLoad({ status: 'error', error: e });
    }
  }, [api]);
  useEffect(() => {
    const c = new AbortController();
    void reload(c.signal);
    return () => c.abort();
  }, [reload]);

  const aplicar = async (tpl: TemplateSummary) => {
    setBusy(tpl.id);
    setError(null);
    try { setApplied(await api.applyTemplate(tpl.id)); } catch (e) { setError(e); } finally { setBusy(null); }
  };

  let body;
  if (load.status === 'loading') body = <Center p="xl"><Loader size="sm" aria-label={t('telas.carregando')} /></Center>;
  else if (load.status === 'error') body = <Text size="sm" role="alert">{problemMessage(load.error, t)}</Text>;
  else if (load.list.length === 0) body = <Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.templates.vazio')}</Text>;
  else {
    body = (
      <SimpleGrid cols={{ base: 1, sm: 2, md: 3, lg: 4 }} data-testid="template-cards">
        {load.list.map((tpl) => (
          <Card key={tpl.id} withBorder padding="sm" data-testid="template-card" data-template={tpl.id}>
            <Stack gap={6}>
              <Miniatura template={tpl} />
              <Text fw={600}>{tpl.name}</Text>
              <Text size="xs" style={{ color: chrome.dimmed }}>
                {t('telas.templates.resumo', { modo: t(`telas.paineis.modo.${tpl.mode}`), n: tpl.widgetCount })}
                {tpl.category ? ` · ${tpl.category}` : ''}
              </Text>
              <Group gap={4}>
                {/* Cores dos tokens da moldura, com contraste AA nos dois esquemas (como na lista de painéis). */}
                <Badge tt="none" size="sm" variant="default"
                  styles={{ root: { background: chrome.hover, color: tpl.missingDatasets.length ? chrome.text : chrome.positive } }}>
                  {tpl.missingDatasets.length
                    ? t('telas.templates.ausentes', { n: tpl.missingDatasets.length })
                    : t('telas.templates.todos-presentes')}
                </Badge>
                {tpl.source === 'product' && <Badge tt="none" size="sm" variant="outline" styles={{ root: { color: chrome.text, borderColor: chrome.border } }}>{t('telas.templates.do-produto')}</Badge>}
              </Group>
              <Group gap={4} justify="space-between">
                <Button size="compact-xs" color={strong} autoContrast loading={busy === tpl.id} data-testid="template-apply"
                  aria-label={t('telas.templates.aplicar-nome', { nome: tpl.name })} onClick={() => void aplicar(tpl)}>
                  {t('telas.templates.aplicar')}
                </Button>
                {tpl.source === 'tenant' && (
                  <Button size="compact-xs" variant="subtle" color="red" aria-label={t('telas.templates.excluir-nome', { nome: tpl.name })}
                    onClick={() => setConfirm(tpl)}>{t('telas.paineis.excluir')}</Button>
                )}
              </Group>
            </Stack>
          </Card>
        ))}
      </SimpleGrid>
    );
  }

  return (
    <Stack data-screen="templates" data-state={load.status} gap="sm" p="md" style={{ ['--mantine-color-dimmed' as string]: chrome.dimmed }}>
      <Title order={2}>{t('telas.templates.titulo')}</Title>
      <Text size="sm" style={{ color: chrome.dimmed }}>{t('telas.templates.lead')}</Text>
      {error !== null && <Text size="sm" role="alert">{problemMessage(error, t)}</Text>}
      {body}
      {packages && <SecaoDePacotes />}
      <Dialogo opened={applied !== null} onClose={() => setApplied(null)} title={t('telas.templates.relatorio')}>
        {applied && (
          <Stack gap="sm" data-testid="template-report">
            <Text size="sm">{t('telas.templates.criado', { nome: applied.dashboard.name })}</Text>
            {applied.presentDatasets.length > 0 && (<>
              <Text size="sm" fw={600}>{t('telas.templates.presentes')}</Text>
              <List size="sm" data-testid="template-present">{applied.presentDatasets.map((k) => <List.Item key={k}>{k}</List.Item>)}</List>
            </>)}
            {applied.missingDatasets.length > 0 && (<>
              <Text size="sm" fw={600}>{t('telas.templates.faltam')}</Text>
              <List size="sm" data-testid="template-missing">{applied.missingDatasets.map((k) => <List.Item key={k}>{k}</List.Item>)}</List>
              <Text size="xs" style={{ color: chrome.dimmed }}>{t('telas.templates.faltam-explica')}</Text>
            </>)}
            <Group justify="flex-end">
              <Button size="xs" variant="default" onClick={() => setApplied(null)}>{t('telas.templates.fechar')}</Button>
              <Button size="xs" color={strong} autoContrast data-testid="template-open" onClick={() => onOpen(applied.dashboard.id)}>
                {t('telas.templates.abrir')}
              </Button>
            </Group>
          </Stack>
        )}
      </Dialogo>
      <Dialogo opened={confirm !== null} onClose={() => setConfirm(null)} title={t('telas.templates.excluir-titulo')}>
        {confirm && (
          <Stack gap="sm">
            <Text size="sm">{t('telas.templates.excluir-confirma', { nome: confirm.name })}</Text>
            <Group justify="flex-end">
              <Button size="xs" variant="default" onClick={() => setConfirm(null)}>{t('editor.cancelar')}</Button>
              <Button size="xs" color="red" onClick={async () => {
                const alvo = confirm;
                setConfirm(null);
                setError(null);
                try { await api.deleteTemplate(alvo.id); await reload(); } catch (e) { setError(e); }
              }}>{t('telas.paineis.excluir')}</Button>
            </Group>
          </Stack>
        )}
      </Dialogo>
    </Stack>
  );
}
