// Camadas (tarefa 2.2): lista dos widgets na ordem do documento, com os filhos sob a estrutura, para
// selecionar, renomear, ocultar, bloquear e reordenar. Toda ação é comando desfazível.
import { useState } from 'react';
import { ActionIcon, Group, Stack, Text, TextInput, UnstyledButton } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { resolveText } from '../contrato/texto';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard, DashboardWidget } from '../modelo';
import { reorderWidget, updateWidget } from './comandos';
import type { EditorStore } from './store';

interface Props { store: EditorStore; doc: Dashboard; selection: readonly string[]; chrome: ThemeTokens }

/** Nome na lista: o do widget, o título, ou o nome do tipo. */
export function useLayerName() {
  const { widgets, i18n } = useArchBoard();
  return (w: DashboardWidget) => w.name ?? (typeof w.props?.title === 'string' && w.props.title ? w.props.title
    : resolveText(widgets.get(w.type)?.name ?? w.type, i18n));
}

export function Camadas({ store, doc, selection, chrome }: Props) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const nameOf = useLayerName();
  const [editing, setEditing] = useState<string | null>(null);
  const [draft, setDraft] = useState('');
  const list = doc.widgets ?? [];
  const selected = new Set(selection);

  // Árvore: cada estrutura seguida dos filhos, recuados.
  const rows: { w: DashboardWidget; depth: number }[] = [];
  const visit = (parent: string | undefined, depth: number) => {
    for (const w of list) if ((w.parent?.id ?? undefined) === parent) { rows.push({ w, depth }); visit(w.id, depth + 1); }
  };
  visit(undefined, 0);

  // Vizinho do mesmo pai, para subir e descer só entre irmãos.
  const sibling = (w: DashboardWidget, dir: -1 | 1) => {
    const same = list.map((x, i) => ({ x, i })).filter(({ x }) => (x.parent?.id ?? undefined) === (w.parent?.id ?? undefined));
    const at = same.findIndex(({ x }) => x.id === w.id);
    return same[at + dir]?.i;
  };
  const commit = (w: DashboardWidget) => {
    const v = draft.trim();
    setEditing(null);
    if (v !== (w.name ?? '')) store.execute(updateWidget(w.id, { name: v || undefined }, 'editor.comando.renomear'));
  };

  return (
    <Stack gap={2} data-testid="layers" role="list" aria-label={t('editor.esquerdo.camadas')}>
      {rows.map(({ w, depth }) => {
        const name = nameOf(w);
        const up = sibling(w, -1);
        const down = sibling(w, 1);
        return (
          <Group key={w.id} role="listitem" gap={2} wrap="nowrap" data-layer={w.id}
            style={{ paddingLeft: depth * 12, borderRadius: 4, background: selected.has(w.id) ? chrome.hover : undefined, opacity: w.hidden ? 0.6 : 1 }}>
            {editing === w.id
              ? <TextInput size="xs" autoFocus value={draft} style={{ flex: 1 }} aria-label={t('editor.camada.nome')}
                  onChange={(e) => setDraft(e.currentTarget.value)} onBlur={() => commit(w)}
                  onKeyDown={(e) => { if (e.key === 'Enter') commit(w); if (e.key === 'Escape') setEditing(null); }} />
              : <UnstyledButton style={{ flex: 1, minWidth: 0, padding: '2px 4px', fontSize: 13 }} aria-pressed={selected.has(w.id)}
                  onClick={(e) => store.select(e.shiftKey ? [...selection.filter((x) => x !== w.id), w.id] : [w.id])}
                  onDoubleClick={() => { setEditing(w.id); setDraft(w.name ?? name); }}>
                  <Text size="sm" truncate>{name}</Text>
                  <Text size="xs" style={{ color: chrome.dimmed }} truncate>{w.id}</Text>
                </UnstyledButton>}
            <ActionIcon variant="subtle" size="sm" aria-label={t('editor.camada.renomear', { name })} onClick={() => { setEditing(w.id); setDraft(w.name ?? name); }}>
              <span aria-hidden>✎</span>
            </ActionIcon>
            <ActionIcon variant="subtle" size="sm" aria-pressed={!!w.hidden} aria-label={t('editor.camada.ocultar', { name })}
              onClick={() => store.execute(updateWidget(w.id, { hidden: w.hidden ? undefined : true }, 'editor.comando.ocultar'))}>
              <span aria-hidden>{w.hidden ? '○' : '◉'}</span>
            </ActionIcon>
            <ActionIcon variant="subtle" size="sm" aria-pressed={!!w.locked} aria-label={t('editor.camada.bloquear', { name })}
              onClick={() => store.execute(updateWidget(w.id, { locked: w.locked ? undefined : true }, 'editor.comando.bloquear'))}>
              <span aria-hidden>{w.locked ? '▣' : '□'}</span>
            </ActionIcon>
            <ActionIcon variant="subtle" size="sm" disabled={up === undefined} aria-label={t('editor.camada.subir', { name })}
              onClick={() => up !== undefined && store.execute(reorderWidget(w.id, up))}><span aria-hidden>↑</span></ActionIcon>
            <ActionIcon variant="subtle" size="sm" disabled={down === undefined} aria-label={t('editor.camada.descer', { name })}
              onClick={() => down !== undefined && store.execute(reorderWidget(w.id, down))}><span aria-hidden>↓</span></ActionIcon>
          </Group>
        );
      })}
    </Stack>
  );
}
