// Gaveta do assistente no designer (add-design-assistant, 4.1, 4.3, 4.4 e 4.5; contrato de telas: `assistant`,
// `draft-accept`, `draft-discard`). Conversa por SSE com a API de sessões; o rascunho proposto vai à camada de
// rascunho do editor (`onDraft`) e só entra no painel quando o autor aceita, como um passo de desfazer.
import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Badge, Box, Button, Drawer, Group, ScrollArea, Stack, Text, TextInput } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { AssistantEvent, AssistantPatch } from '../api/tipos';
import type { EditorStore } from '../editor/store';
import type { ThemeTokens } from '../contrato/widget';
import { enabledTypes } from '../editor/novoWidget';
import { finalizePatch, patchCommand, widgetCatalog } from './patch';
import { useStrongColor } from '../editor/cores';

/** Rascunho que o editor mostra na camada de rascunho. */
export interface DraftShown {
  draftId: string;
  summary: string;
  patch: AssistantPatch;
}

type DraftState = 'pending' | 'accepted' | 'discarded' | 'old';

type Item =
  | { k: 'user'; text: string }
  | { k: 'assistant'; text: string }
  | { k: 'tool'; name: string; status: 'started' | 'finished' | 'failed' }
  | { k: 'draft'; draftId: string; summary: string; patch: AssistantPatch; state: DraftState }
  | { k: 'question'; text: string }
  | { k: 'note'; key: string }
  | { k: 'error'; text: string };

export interface GavetaDoAssistenteProps {
  opened: boolean;
  onClose: () => void;
  dashboardId: string;
  store: EditorStore;
  chrome: ThemeTokens;
  /** `widgets.enabled-types` do tenant. */
  enabledTypesSetting: unknown;
  onDraft: (draft: DraftShown | null) => void;
}

export function GavetaDoAssistente({ opened, onClose, dashboardId, store, chrome, enabledTypesSetting, onDraft }: GavetaDoAssistenteProps) {
  const { api, i18n, widgets: registry } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const [items, setItems] = useState<Item[]>([]);
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const [adjusting, setAdjusting] = useState<string | null>(null);
  const [selection, setSelection] = useState<readonly string[]>(() => store.getState().selection);
  const session = useRef<string | null>(null);
  const loaded = useRef(false);
  const abort = useRef<AbortController | null>(null);

  useEffect(() => store.subscribe(() => setSelection(store.getState().selection)), [store]);

  // Ao abrir pela primeira vez, a conversa mais recente do autor neste painel. Rascunhos antigos aparecem sem
  // ações: foram validados contra o painel daquela hora.
  useEffect(() => {
    if (!opened || loaded.current) return;
    loaded.current = true;
    api.getAssistantSession(dashboardId).then((view) => {
      if (!view) return;
      session.current = view.id;
      const old: Item[] = view.messages.map((m) => ({ k: m.role, text: m.text }));
      for (const d of view.drafts) {
        old.push({ k: 'draft', draftId: d.draftId, summary: d.summary ?? '', patch: d.patch,
          state: d.decision === 'accepted' ? 'accepted' : d.decision === 'discarded' ? 'discarded' : 'old' });
      }
      setItems((cur) => [...old, ...cur]);
    }, () => {});
  }, [opened, api, dashboardId]);

  useEffect(() => () => abort.current?.abort(), []);

  const push = (item: Item) => setItems((cur) => [...cur, item]);
  const onEvent = useCallback((e: AssistantEvent) => {
    setItems((cur) => {
      const last = cur[cur.length - 1];
      switch (e.type) {
        case 'text':
          return last?.k === 'assistant' ? [...cur.slice(0, -1), { k: 'assistant', text: last.text + e.delta }] : [...cur, { k: 'assistant', text: e.delta }];
        case 'tool': {
          let i = -1;
          for (let j = cur.length - 1; j >= 0 && i < 0; j--) { const x = cur[j]!; if (x.k === 'tool' && x.name === e.name && x.status === 'started') i = j; }
          if (e.status !== 'started' && i >= 0) return cur.map((x, j) => (j === i ? { k: 'tool', name: e.name, status: e.status } : x));
          return [...cur, { k: 'tool', name: e.name, status: e.status }];
        }
        case 'draft':
          // Um rascunho pendente por vez: o anterior, sem decisão, sai de cena.
          return [...cur.map((x) => (x.k === 'draft' && x.state === 'pending' ? { ...x, state: 'old' as const } : x)),
            { k: 'draft', draftId: e.draftId, summary: e.summary, patch: e.patch, state: 'pending' }];
        case 'question':
          return [...cur, { k: 'question', text: e.text }];
        case 'error':
          return [...cur, { k: 'error', text: i18n.has(`assistente.erro.${e.code}`) ? t(`assistente.erro.${e.code}`) : t('assistente.erro.generico') }];
        default:
          return cur;
      }
    });
    if (e.type === 'draft') onDraft({ draftId: e.draftId, summary: e.summary, patch: e.patch });
  }, [i18n, t, onDraft]);

  const send = async (ev?: FormEvent) => {
    ev?.preventDefault();
    const pedido = text.trim();
    if (!pedido || busy) return;
    setText('');
    push({ k: 'user', text: pedido });
    setBusy(true);
    const controller = new AbortController();
    abort.current = controller;
    try {
      if (!session.current) {
        const catalog = widgetCatalog(registry.list(), enabledTypes(enabledTypesSetting), i18n);
        session.current = (await api.createAssistantSession(dashboardId, catalog, { signal: controller.signal })).id;
      }
      const sel = [...store.getState().selection];
      await api.sendAssistantMessage(session.current, { text: pedido, ...(sel.length ? { selection: sel } : {}),
        ...(adjusting ? { draftId: adjusting } : {}) }, onEvent, { signal: controller.signal });
    } catch (e) {
      if (!controller.signal.aborted) push({ k: 'error', text: problemMessage(e, t) });
    } finally {
      setAdjusting(null);
      setBusy(false);
      abort.current = null;
    }
  };

  const decide = (draftId: string, decision: 'accepted' | 'discarded') => {
    const item = items.find((x): x is Extract<Item, { k: 'draft' }> => x.k === 'draft' && x.draftId === draftId);
    if (!item || item.state !== 'pending') return;
    if (decision === 'accepted') {
      const { patch, ids } = finalizePatch(store.getState().doc, item.patch);
      store.execute(patchCommand(patch));
      const novos = [...ids.values()];
      if (novos.length > 0) store.select(novos);
    }
    setItems((cur) => [...cur.map((x) => (x.k === 'draft' && x.draftId === draftId ? { ...x, state: decision } : x)),
      { k: 'note', key: decision === 'accepted' ? 'assistente.aceito' : 'assistente.descartado' }]);
    onDraft(null);
    if (session.current) void api.decideAssistantDraft(session.current, draftId, decision).catch(() => {});
  };

  const ajustar = (draftId: string) => {
    setAdjusting(draftId);
    push({ k: 'note', key: 'assistente.ajustando' });
  };

  return (
    <Drawer opened={opened} onClose={onClose} position="right" size={380} withOverlay={false} trapFocus={false} lockScroll={false}
      title={t('editor.assistente')} closeButtonProps={{ 'aria-label': t('assistente.fechar') }} padding="sm"
      styles={{ body: { height: 'calc(100% - 60px)', display: 'flex', flexDirection: 'column' } }}>
      <Box data-testid="assistant" aria-label={t('editor.assistente')} role="region" style={{ display: 'flex', flexDirection: 'column', flex: 1, minHeight: 0 }}>
        <ScrollArea style={{ flex: 1 }} type="auto">
          <Stack gap="xs" data-testid="assistant-chat" pb="xs">
            <Text size="sm" c={chrome.dimmed}>{t('assistente.boas-vindas')}</Text>
            {items.map((it, i) => <Fala key={i} item={it} chrome={chrome} busy={busy}
              onAccept={(id) => decide(id, 'accepted')} onDiscard={(id) => decide(id, 'discarded')} onAdjust={ajustar} />)}
          </Stack>
        </ScrollArea>
        {selection.length > 0 && (
          <Text size="xs" c={chrome.dimmed} data-testid="assistant-selection">{t('assistente.selecao', { ids: selection.join(', ') })}</Text>
        )}
        <form onSubmit={send}>
          <Group gap="xs" wrap="nowrap" mt="xs">
            <TextInput style={{ flex: 1 }} value={text} onChange={(e) => setText(e.currentTarget.value)} disabled={busy}
              aria-label={t('assistente.pedido')} placeholder={adjusting ? t('assistente.ajustando') : t('assistente.pedido')} />
            {busy
              ? <Button variant="default" onClick={() => abort.current?.abort()} data-testid="assistant-cancel">{t('assistente.parar')}</Button>
              : <Button type="submit" color={strong} autoContrast disabled={!text.trim()} data-testid="assistant-send">{t('assistente.enviar')}</Button>}
          </Group>
        </form>
      </Box>
    </Drawer>
  );
}

function Fala({ item, chrome, busy, onAccept, onDiscard, onAdjust }: { item: Item; chrome: ThemeTokens; busy: boolean;
  onAccept: (id: string) => void; onDiscard: (id: string) => void; onAdjust: (id: string) => void }) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  // Cor forte do pacote, com contraste AA no texto do botão (como os outros botões principais do editor).
  const strong = useStrongColor();
  const bolha = (bg: string | undefined) => ({ background: bg, borderRadius: 8, padding: '6px 10px' });
  switch (item.k) {
    case 'user':
      return <Text size="sm" data-role="user" style={{ ...bolha(chrome.hover), alignSelf: 'flex-end', maxWidth: '85%' }}>{item.text}</Text>;
    case 'assistant':
      return <Text size="sm" data-role="assistant" style={{ whiteSpace: 'pre-wrap' }}>{item.text}</Text>;
    case 'tool':
      return (
        <Text size="xs" c={chrome.dimmed} data-role="tool" data-status={item.status}>
          {/* Em andamento, no gerúndio; terminada, no particípio ("Proposta validada"). */}
          {item.status === 'finished' && i18n.has(`assistente.ferramenta.feito.${item.name}`) ? t(`assistente.ferramenta.feito.${item.name}`)
            : i18n.has(`assistente.ferramenta.${item.name}`) ? t(`assistente.ferramenta.${item.name}`) : item.name}
          {item.status === 'failed' ? ` · ${t('assistente.ferramenta.falhou')}` : ''}
        </Text>
      );
    case 'question':
      return <Text size="sm" fw={600} data-testid="assistant-question" style={{ ...bolha(chrome.hover), borderLeft: `3px solid ${chrome.primary}` }}>{item.text}</Text>;
    case 'note':
      return <Text size="xs" c={chrome.dimmed} data-role="note">{t(item.key)}</Text>;
    case 'error':
      return <Text size="sm" role="alert" c="red" data-role="error">{item.text}</Text>;
    case 'draft':
      return (
        <Box data-testid="assistant-draft" data-draft={item.draftId} data-state={item.state}
          style={{ border: `1px solid ${chrome.border}`, borderRadius: 8, padding: 8 }}>
          <Group justify="space-between" gap={4}>
            <Text size="sm" fw={600}>{t('assistente.rascunho')}</Text>
            {item.state !== 'pending' && <Badge size="xs" variant="light">{t(`assistente.estado.${item.state}`)}</Badge>}
          </Group>
          <Text size="sm">{item.summary}</Text>
          {item.state === 'pending' && (
            <Group gap={6} mt={6}>
              <Button size="compact-sm" color={strong} autoContrast onClick={() => onAccept(item.draftId)} data-testid="draft-accept">{t('assistente.aceitar')}</Button>
              <Button size="compact-sm" variant="default" disabled={busy} onClick={() => onAdjust(item.draftId)} data-testid="draft-adjust">{t('assistente.ajustar')}</Button>
              <Button size="compact-sm" variant="default" onClick={() => onDiscard(item.draftId)} data-testid="draft-discard">{t('assistente.descartar')}</Button>
            </Group>
          )}
        </Box>
      );
  }
}
