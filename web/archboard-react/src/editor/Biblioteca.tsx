// Biblioteca de componentes (tarefa 2.1; spec designer, "Montagem por arrastar e soltar" e "Parâmetros
// do tenant no editor"): tipos registrados e liberados pelo tenant, por categoria, com busca. Arrastar
// para a grade cria o widget na posição; Enter ou clique cria no fim da grade.
import { useMemo, useState } from 'react';
import { Stack, Text, TextInput, UnstyledButton } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { resolveText } from '../contrato/texto';
import type { WidgetCategory, ThemeTokens } from '../contrato/widget';
import type { AnyWidgetDefinition } from '../registro/registro';

/** Ordem das categorias na biblioteca (RFC-003, seção 4). */
export const CATEGORY_ORDER: readonly WidgetCategory[] = ['indicator', 'chart', 'table', 'content', 'control', 'structure', 'map', 'screen'];

/** Tipo arrastado no momento: o `dragover` não lê o conteúdo da transferência, só o `drop`. */
export interface DragSource { type: string | null }

interface Props {
  allowed: (type: string) => boolean;
  drag: DragSource;
  onAdd: (def: AnyWidgetDefinition) => void;
  chrome: ThemeTokens;
}

export function Biblioteca({ allowed, drag, onAdd, chrome }: Props) {
  const { widgets, i18n } = useArchBoard();
  const [query, setQuery] = useState('');
  const groups = useMemo(() => {
    const q = query.trim().toLocaleLowerCase(i18n.locale);
    const defs = widgets.list().filter((d) => allowed(d.type)).map((d) => ({ def: d, name: resolveText(d.name, i18n) }))
      .filter(({ def, name }) => !q || name.toLocaleLowerCase(i18n.locale).includes(q) || def.type.includes(q));
    return CATEGORY_ORDER.map((cat) => ({ cat, items: defs.filter(({ def }) => def.category === cat) })).filter((g) => g.items.length > 0);
  }, [widgets, allowed, query, i18n]);

  return (
    <Stack gap="xs" data-testid="widget-library">
      <TextInput size="xs" type="search" aria-label={i18n.t('editor.biblioteca.buscar')} placeholder={i18n.t('editor.biblioteca.buscar')}
        value={query} onChange={(e) => setQuery(e.currentTarget.value)} />
      {groups.length === 0 && <Text size="sm" style={{ color: chrome.dimmed }}>{i18n.t('editor.biblioteca.nada')}</Text>}
      {groups.map(({ cat, items }) => (
        <Stack key={cat} gap={2} role="group" aria-label={i18n.t(`editor.categoria.${cat}`)}>
          <Text size="xs" fw={600} style={{ color: chrome.dimmed }}>{i18n.t(`editor.categoria.${cat}`)}</Text>
          {items.map(({ def, name }) => (
            <UnstyledButton key={def.type} data-testid={`library-${def.type}`} data-rgl-draggable draggable
              onDragStart={(e) => { drag.type = def.type; e.dataTransfer.setData('text/plain', def.type); e.dataTransfer.effectAllowed = 'copy'; }}
              onDragEnd={() => { drag.type = null; }}
              onClick={() => onAdd(def)}
              title={i18n.t('editor.biblioteca.adicionar', { name })}
              style={{ display: 'flex', justifyContent: 'space-between', gap: 8, padding: '4px 8px', borderRadius: 4,
                border: `1px solid ${chrome.border}`, cursor: 'grab', fontSize: 13 }}>
              <span>{name}</span>
              <span aria-hidden style={{ color: chrome.dimmed, fontSize: 11, fontFamily: 'monospace' }}>{def.type}</span>
            </UnstyledButton>
          ))}
        </Stack>
      ))}
    </Stack>
  );
}
