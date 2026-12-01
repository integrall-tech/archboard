// Biblioteca de componentes (tarefa 2.1; spec designer, "Montagem por arrastar e soltar" e "Parâmetros
// do tenant no editor"): tipos registrados e liberados pelo tenant, por categoria, com busca. Arrastar
// para a grade cria o widget na posição; Enter ou clique cria no fim da grade.
import { useMemo, useState } from 'react';
import { Stack, Text, TextInput, UnstyledButton } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { resolveText } from '../contrato/texto';
import type { WidgetCategory, ThemeTokens } from '../contrato/widget';
import type { AnyWidgetDefinition } from '../registro/registro';
import { useIconeDoWidget } from '../icones/editor';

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
        <Stack key={cat} gap={4} role="group" aria-label={i18n.t(`editor.categoria.${cat}`)}>
          <Text size="xs" fw={600} style={{ color: chrome.dimmed }}>{i18n.t(`editor.categoria.${cat}`)}</Text>
          {/* Ladrilhos: ícone em cima e o nome embaixo. */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(84px, 1fr))', gap: 6 }}>
            {items.map(({ def, name }) => (
              <Ladrilho key={def.type} def={def} name={name} chrome={chrome} drag={drag} onAdd={onAdd}
                titulo={i18n.t('editor.biblioteca.adicionar', { name })} />
            ))}
          </div>
        </Stack>
      ))}
    </Stack>
  );
}

/** Tamanho do ícone no ladrilho da biblioteca. */
export const ICONE_LADRILHO = 56;

function Ladrilho({ def, name, chrome, drag, onAdd, titulo }: {
  def: AnyWidgetDefinition; name: string; chrome: ThemeTokens; drag: Props['drag']; onAdd: Props['onAdd']; titulo: string;
}) {
  const icone = useIconeDoWidget(def.type, def.icon, ICONE_LADRILHO);
  return (
    <UnstyledButton data-testid={`library-${def.type}`} data-rgl-draggable draggable
      onDragStart={(e) => { drag.type = def.type; e.dataTransfer.setData('text/plain', def.type); e.dataTransfer.effectAllowed = 'copy'; }}
      onDragEnd={() => { drag.type = null; }}
      onClick={() => onAdd(def)}
      title={titulo}
      style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 4, padding: '6px 2px', borderRadius: 6,
        border: `1px solid ${chrome.border}`, cursor: 'grab', minHeight: 100 }}>
      {icone}
      <span style={{ fontSize: 11, lineHeight: 1.2, textAlign: 'center', overflowWrap: 'anywhere' }}>{name}</span>
    </UnstyledButton>
  );
}
