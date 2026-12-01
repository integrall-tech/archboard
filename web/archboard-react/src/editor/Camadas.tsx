// Camadas (tarefa 2.2): lista dos widgets na ordem do documento, com os filhos sob a estrutura, para
// selecionar, renomear, ocultar, bloquear e reordenar. Toda ação é comando desfazível.
import { useState } from 'react';
import { ActionIcon, Group, Stack, Text, TextInput, UnstyledButton } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { resolveText } from '../contrato/texto';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard, DashboardWidget } from '../modelo';
import { reorderWidget, updateWidget } from './comandos';
import { caixaDe, reordenarCamadas } from './canvas/comandos';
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

  // No canvas, a ordem das camadas é a de empilhamento: o de cima (z maior) primeiro (add-free-canvas, 3.4).
  const canvas = doc.layout?.mode === 'canvas';
  const irmaos = (parent: string | undefined) => {
    const same = list.filter((w) => (w.parent?.id ?? undefined) === parent);
    return canvas ? [...same].sort((a, b) => caixaDe(b).z! - caixaDe(a).z! || (a.id < b.id ? -1 : 1)) : same;
  };
  // Árvore: cada estrutura seguida dos filhos, recuados.
  const rows: { w: DashboardWidget; depth: number }[] = [];
  const visit = (parent: string | undefined, depth: number) => {
    for (const w of irmaos(parent)) { rows.push({ w, depth }); visit(w.id, depth + 1); }
  };
  visit(undefined, 0);

  // Vizinho do mesmo pai, para subir e descer só entre irmãos.
  const sibling = (w: DashboardWidget, dir: -1 | 1) => {
    const same = list.map((x, i) => ({ x, i })).filter(({ x }) => (x.parent?.id ?? undefined) === (w.parent?.id ?? undefined));
    const at = same.findIndex(({ x }) => x.id === w.id);
    return same[at + dir]?.i;
  };
  // Subir e descer: no canvas, uma camada para a frente ou para trás; na grade, a posição na lista.
  const mover = (w: DashboardWidget, dir: -1 | 1) => {
    if (canvas) { store.execute(reordenarCamadas([w.id], dir === -1 ? 'frente' : 'tras')); return; }
    const alvo = sibling(w, dir);
    if (alvo !== undefined) store.execute(reorderWidget(w.id, alvo));
  };
  const podeMover = (w: DashboardWidget, dir: -1 | 1) => {
    if (!canvas) return sibling(w, dir) !== undefined;
    const lista = irmaos(w.parent?.id);
    const i = lista.findIndex((x) => x.id === w.id);
    return dir === -1 ? i > 0 : i < lista.length - 1;
  };
  const commit = (w: DashboardWidget) => {
    const v = draft.trim();
    setEditing(null);
    if (v !== (w.name ?? '')) store.execute(updateWidget(w.id, { name: v || undefined }, 'editor.comando.renomear'));
  };

  return (
    <Stack gap={2} data-testid={canvas ? 'canvas-layers' : 'layers'} role="list" aria-label={t('editor.esquerdo.camadas')}>
      {rows.map(({ w, depth }) => {
        const name = nameOf(w);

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
            <ActionIcon variant="subtle" size="sm" disabled={!podeMover(w, -1)} aria-label={t('editor.camada.subir', { name })}
              onClick={() => mover(w, -1)}><span aria-hidden>↑</span></ActionIcon>
            <ActionIcon variant="subtle" size="sm" disabled={!podeMover(w, 1)} aria-label={t('editor.camada.descer', { name })}
              onClick={() => mover(w, 1)}><span aria-hidden>↓</span></ActionIcon>
          </Group>
        );
      })}
    </Stack>
  );
}
