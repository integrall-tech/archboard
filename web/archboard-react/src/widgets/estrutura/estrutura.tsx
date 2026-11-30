// Widgets de estrutura (ADR-022; RFC-003, seção 4.1): container, group, tabs e carousel. Os filhos são
// widgets do painel com `parent` apontando para cá; o visualizador os desenha na grade interna.
import { useEffect, useState } from 'react';
import { ActionIcon, Group, Stack, Tabs, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { ConfigField, I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, catalogWidget } from '../comum/definir';
import { Titulo } from '../comum/Titulo';
import { useStructure, useWidgetId } from '../../visualizador/estrutura';

interface Slot { key: string; label?: I18nText }

export interface StructureProps {
  title?: I18nText;
  tabs?: readonly Slot[];
  defaultTab?: string;
  pages?: readonly Slot[];
  intervalSeconds?: number;
}

const reducedMotion = () => typeof window !== 'undefined' && typeof window.matchMedia === 'function'
  && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

const scroll = { flex: 1, minHeight: 0, overflow: 'auto' } as const;

function Container({ props, theme }: WidgetRenderProps<StructureProps>) {
  const id = useWidgetId();
  const { renderChildren } = useStructure();
  return (
    <Stack gap={4} h="100%" p={8}>
      <Titulo text={props.title} theme={theme} />
      <div style={scroll}>{id && renderChildren(id)}</div>
    </Stack>
  );
}

function GroupWidget() {
  const id = useWidgetId();
  const { renderChildren } = useStructure();
  return <div style={{ height: '100%', overflow: 'auto' }}>{id && renderChildren(id)}</div>;
}

function TabsWidget({ props, theme }: WidgetRenderProps<StructureProps>) {
  const id = useWidgetId();
  const { i18n } = useArchBoard();
  const { renderChildren } = useStructure();
  const tabs = props.tabs ?? [];
  const [active, setActive] = useState<string | null>(props.defaultTab ?? tabs[0]?.key ?? null);
  return (
    <Tabs value={active} onChange={setActive} keepMounted={false} h="100%" p={8}
      style={{ display: 'flex', flexDirection: 'column', fontFamily: theme.tokens.fontFamily }}>
      <Tabs.List>
        {tabs.map((t) => <Tabs.Tab key={t.key} value={t.key}>{t.label ? resolveText(t.label, i18n) : t.key}</Tabs.Tab>)}
      </Tabs.List>
      {tabs.map((t) => (
        <Tabs.Panel key={t.key} value={t.key} pt={8} style={scroll}>{id && renderChildren(id, t.key)}</Tabs.Panel>
      ))}
    </Tabs>
  );
}

/** Intervalo padrão do carrossel, em segundos (RFC-003, seção 4.1). */
export const CAROUSEL_DEFAULT_SECONDS = 8;

function Carousel({ props, theme }: WidgetRenderProps<StructureProps>) {
  const id = useWidgetId();
  const { i18n } = useArchBoard();
  const { renderChildren } = useStructure();
  const pages = props.pages ?? [];
  const [index, setIndex] = useState(0);
  const [paused, setPaused] = useState(false);
  const [hover, setHover] = useState(false);
  const still = reducedMotion();
  const seconds = Math.max(1, props.intervalSeconds ?? CAROUSEL_DEFAULT_SECONDS);
  const running = !still && !paused && !hover && pages.length > 1;

  useEffect(() => {
    if (!running) return;
    const t = setInterval(() => setIndex((i) => (i + 1) % pages.length), seconds * 1000);
    return () => clearInterval(t);
  }, [running, seconds, pages.length]);

  const page = pages[Math.min(index, Math.max(0, pages.length - 1))];
  const go = (d: number) => setIndex((i) => (i + d + pages.length) % pages.length);
  return (
    // Pausa ao passar o mouse ou focar dentro (WCAG 2.2.2); com movimento reduzido, só troca pelo usuário.
    <Stack gap={4} h="100%" p={8} role="region" aria-roledescription={i18n.t('widget.carrossel.papel')}
      onMouseEnter={() => setHover(true)} onMouseLeave={() => setHover(false)}
      onFocus={() => setHover(true)} onBlur={() => setHover(false)} style={{ fontFamily: theme.tokens.fontFamily }}>
      <div style={scroll} aria-live={running ? 'off' : 'polite'}>{id && page && renderChildren(id, page.key)}</div>
      {pages.length > 1 && (
        <Group justify="center" gap="xs">
          <ActionIcon variant="subtle" size="sm" onClick={() => go(-1)} aria-label={i18n.t('widget.carrossel.anterior')}><span aria-hidden>‹</span></ActionIcon>
          <Text size="xs" style={{ color: theme.tokens.dimmed }}>{i18n.t('widget.carrossel.pagina', { n: index + 1, total: pages.length })}</Text>
          <ActionIcon variant="subtle" size="sm" onClick={() => go(1)} aria-label={i18n.t('widget.carrossel.proxima')}><span aria-hidden>›</span></ActionIcon>
          {!still && (
            <ActionIcon variant="subtle" size="sm" onClick={() => setPaused((p) => !p)} aria-pressed={paused}
              aria-label={i18n.t(paused ? 'widget.carrossel.continuar' : 'widget.carrossel.pausar')}>
              <span aria-hidden>{paused ? '▶' : '❚❚'}</span>
            </ActionIcon>
          )}
        </Group>
      )}
    </Stack>
  );
}

const base = {
  category: 'structure' as const,
  defaultSize: { grid: { w: 12, h: 20 }, canvas: { w: 640, h: 400 } },
  minSize: { grid: { w: 4, h: 6 }, canvas: { w: 200, h: 120 } },
};
const SLOTS = (path: string, label: string): ConfigField => ({ path, label, kind: 'custom', editor: 'structure-slots' });

export const structureWidgets = [
  catalogWidget<StructureProps>({ ...base, type: 'container', icon: 'container', defaultProps: {}, fields: [FIELD.title], render: Container }),
  catalogWidget<StructureProps>({ ...base, type: 'group', icon: 'group', defaultProps: {}, fields: [], render: GroupWidget }),
  catalogWidget<StructureProps>({ ...base, type: 'tabs', icon: 'tabs', defaultProps: { tabs: [] },
    fields: [SLOTS('tabs', 'widget.config.abas'), { path: 'defaultTab', label: 'widget.config.aba-inicial', kind: 'text' }], render: TabsWidget }),
  catalogWidget<StructureProps>({ ...base, type: 'carousel', icon: 'carousel', defaultProps: { pages: [], intervalSeconds: CAROUSEL_DEFAULT_SECONDS },
    fields: [SLOTS('pages', 'widget.config.paginas'), { path: 'intervalSeconds', label: 'widget.config.intervalo', kind: 'number' }], render: Carousel }),
] as const;
