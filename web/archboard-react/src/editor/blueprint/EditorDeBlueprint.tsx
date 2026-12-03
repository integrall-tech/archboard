// Editor do blueprint (add-blueprint, tarefas 3.2 e 3.3; contrato da tela "blueprint" do protótipo): paleta de
// nós e lista de widgets à esquerda, grafo no centro (@xyflow/react, ADR-010) e propriedades à direita. O
// documento continua no store do editor: cada alteração do grafo é um comando desfazível.
import { memo, useCallback, useEffect, useMemo, useState, type DragEvent } from 'react';
import { Badge, Button, Group, Stack, Text, Tooltip } from '@mantine/core';
import {
  Background, Controls, Handle, Position, ReactFlow, ReactFlowProvider, useReactFlow,
  type Connection, type Edge, type FinalConnectionState, type Node, type NodeChangeset, type EdgeChangeset, type NodeProps,
} from '@xyflow/react';
import '@xyflow/react/dist/style.css';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { ThemeTokens } from '../../contrato/widget';
import { resolveText } from '../../contrato/texto';
import type { Dashboard } from '../../modelo';
import {
  NODE_KINDS, RELOAD_ACTION, closesCycle, newNodeConfig, nextNodeId, orphanNodes, portsOf, splitEnd,
  type BlueprintNode, type NodeContext, type NodeKind,
} from '../../blueprint/grafo';
import type { EditorStore } from '../store';
import { addNode, connect, moveNodes, removeElements } from './comandos';

/** Tipo de arrasto da paleta para o grafo. */
const DRAG_TYPE = 'application/x-archboard-blueprint-node';
const NODE_WIDTH = 220;
const PORT_ROW = 18;
const HEADER = 50;

type NodeData = {
  node: BlueprintNode;
  title: string;
  summary: string;
  inputs: { name: string; label: string }[];
  outputs: { name: string; label: string }[];
  orphan: boolean;
  chrome: ThemeTokens;
};
type FlowNode = Node<NodeData, 'bp'>;
type FlowEdge = Edge<{ index: number }>;

// Listas vazias estáveis: um array novo a cada render recalcularia o grafo em laço.
const NO_NODES: BlueprintNode[] = [];
const NO_EDGES: { from: string; to: string }[] = [];

export interface EditorDeBlueprintProps {
  store: EditorStore;
  doc: Dashboard;
  chrome: ThemeTokens;
  scheme: 'light' | 'dark';
  context: NodeContext;
}

export function EditorDeBlueprint(props: EditorDeBlueprintProps) {
  return <ReactFlowProvider><Conteudo {...props} /></ReactFlowProvider>;
}

function Conteudo({ store, doc, chrome, scheme, context }: EditorDeBlueprintProps) {
  const { i18n, widgets: registry } = useArchBoard();
  const t = i18n.t;
  const flow = useReactFlow<FlowNode, FlowEdge>();
  const [selected, setSelected] = useState<string | undefined>();
  const [notice, setNotice] = useState<string | undefined>();

  const nodes = doc.blueprint?.nodes ?? NO_NODES;
  const edges = doc.blueprint?.edges ?? NO_EDGES;
  const orphans = useMemo(() => new Set(orphanNodes(doc)), [doc]);

  const portLabel = useCallback((node: BlueprintNode, port: string, out: boolean): string => {
    if (node.kind === 'widget' && port !== RELOAD_ACTION) {
      const w = (doc.widgets ?? []).find((x) => x.id === node.ref);
      const def = w && registry.get(w.type);
      const spec = (out ? def?.events : def?.actions)?.find((s) => s.name === port);
      if (spec) return resolveText(spec.label, i18n);
    }
    return t(`blueprint.porta.${port}`);
  }, [doc.widgets, registry, i18n, t]);

  const describe = useCallback((n: BlueprintNode): { title: string; summary: string } => {
    const widgetName = (id: string | undefined) => {
      const w = (doc.widgets ?? []).find((x) => x.id === id);
      return w ? (w.name || w.id) : t('blueprint.widget-removido', { id: id ?? '' });
    };
    switch (n.kind) {
      case 'widget': return { title: widgetName(n.ref), summary: n.ref ?? '' };
      case 'stream': return { title: t('blueprint.tipo.stream'), summary: widgetName(n.ref) };
      case 'condition': case 'transform': return { title: t(`blueprint.tipo.${n.kind}`), summary: n.expr ?? '' };
      case 'variable': return { title: t('blueprint.tipo.variable'), summary: n.expr ? `${n.key} = ${n.expr}` : (n.key ?? '') };
      case 'timer': return { title: t('blueprint.tipo.timer'), summary: t('blueprint.resumo.timer', { s: n.intervalSeconds ?? 0 }) };
      case 'visibility': return { title: t('blueprint.tipo.visibility'), summary: (n.targets ?? []).map(widgetName).join(', ') };
      case 'popup': case 'navigate': {
        const tg = n.target;
        const alvo = !tg ? '' : tg.type === 'group' ? widgetName(tg.ref) : tg.type === 'dashboard' ? (tg.slot ?? '') : (tg.route ?? '');
        return { title: t(`blueprint.tipo.${n.kind}`), summary: alvo };
      }
    }
  }, [doc.widgets, t]);

  /** Nós do grafo a partir do documento; a seleção e o tamanho medido ficam do estado anterior. */
  const build = useCallback((prev: readonly FlowNode[]): FlowNode[] => {
    const before = new Map(prev.map((p) => [p.id, p]));
    return nodes.map((n) => {
      const ports = portsOf(n, doc, registry);
      const { title, summary } = describe(n);
      const old = before.get(n.id);
      return {
        id: n.id, type: 'bp', position: { x: n.x, y: n.y }, selected: old?.selected ?? false, measured: old?.measured,
        ariaLabel: `${t(`blueprint.tipo.${n.kind}`)}: ${title}`,
        data: {
          node: n, title, summary, orphan: orphans.has(n.id), chrome,
          inputs: ports.inputs.map((p) => ({ name: p, label: portLabel(n, p, false) })),
          outputs: ports.outputs.map((p) => ({ name: p, label: portLabel(n, p, true) })),
        },
      };
    });
  }, [nodes, doc, registry, describe, orphans, chrome, portLabel, t]);

  const [flowNodes, setFlowNodes] = useState<FlowNode[]>(() => build([]));
  useEffect(() => { setFlowNodes((prev) => build(prev)); }, [build]);

  const buildEdges = useCallback((prev: readonly FlowEdge[]): FlowEdge[] => {
    const sel = new Set(prev.filter((e) => e.selected).map((e) => e.id));
    const out: FlowEdge[] = [];
    edges.forEach((e, index) => {
      const a = splitEnd(e.from);
      const b = splitEnd(e.to);
      if (!a || !b) return;
      const id = `${e.from}->${e.to}`;
      out.push({ id, source: a.node, sourceHandle: a.port, target: b.node, targetHandle: b.port, data: { index }, selected: sel.has(id) });
    });
    return out;
  }, [edges]);
  const [flowEdges, setFlowEdges] = useState<FlowEdge[]>(() => buildEdges([]));
  useEffect(() => { setFlowEdges((prev) => buildEdges(prev)); }, [buildEdges]);

  // Só seleção, tamanho e posição durante o arrasto ficam locais; excluir passa pelo comando (onDelete).
  const onNodesChange = useCallback((changes: NodeChangeset<FlowNode>) => {
    for (const c of changes.getByType('remove')) changes.remove(c);
    setFlowNodes((n) => changes.applyTo(n));
  }, []);
  const onEdgesChange = useCallback((changes: EdgeChangeset<FlowEdge>) => {
    for (const c of changes.getByType('remove')) changes.remove(c);
    setFlowEdges((e) => changes.applyTo(e));
  }, []);

  const isValidConnection = useCallback((c: Connection | FlowEdge) => {
    if (!c.source || !c.target || !c.sourceHandle || !c.targetHandle) return false;
    return !closesCycle(nodes, edges, c.source, c.target);
  }, [nodes, edges]);

  const onConnect = useCallback((c: Connection) => {
    setNotice(undefined);
    store.execute(connect(`${c.source}:${c.sourceHandle}`, `${c.target}:${c.targetHandle}`));
  }, [store]);

  // Ligação solta sobre uma porta e recusada: o motivo vai para o aviso (spec blueprint, "Ciclo direto").
  const onConnectEnd = useCallback((_e: MouseEvent | TouchEvent, s: FinalConnectionState) => {
    if (s.isValid === false && s.toHandle) setNotice(t('blueprint.aviso.ciclo'));
  }, [t]);

  const onNodeDragStop = useCallback((_e: unknown, _n: FlowNode, dragged: FlowNode[]) => {
    const moved = new Map<string, { x: number; y: number }>();
    for (const d of dragged) {
      const orig = nodes.find((n) => n.id === d.id);
      if (orig && (Math.round(d.position.x) !== orig.x || Math.round(d.position.y) !== orig.y)) moved.set(d.id, d.position);
    }
    if (moved.size > 0) store.execute(moveNodes(moved));
  }, [nodes, store]);

  const onDelete = useCallback(({ nodes: ns, edges: es }: { nodes: FlowNode[]; edges: FlowEdge[] }) => {
    if (ns.length === 0 && es.length === 0) return;
    store.execute(removeElements(ns.map((n) => n.id), es.map((e) => e.data?.index ?? -1)));
    if (ns.some((n) => n.id === selected)) setSelected(undefined);
  }, [store, selected]);

  /** Acrescenta um nó: no ponto do arrasto ou no centro da área visível, sem cobrir outro nó. */
  const add = useCallback((make: (id: string) => BlueprintNode | undefined, at?: { x: number; y: number }) => {
    const current = store.getState().doc;
    const id = nextNodeId(current);
    let pos = at;
    if (!pos) {
      const el = document.querySelector('[data-testid="blueprint-canvas"]')?.getBoundingClientRect();
      pos = el ? flow.screenToFlowPosition({ x: el.left + el.width / 2 - NODE_WIDTH / 2, y: el.top + el.height / 3 }) : { x: 40, y: 40 };
      const taken = (p: { x: number; y: number }) => (current.blueprint?.nodes ?? []).some((n) => Math.abs(n.x - p.x) < 40 && Math.abs(n.y - p.y) < 40);
      while (taken(pos)) pos = { x: pos.x + 32, y: pos.y + 32 };
    }
    const node = make(id);
    if (!node) return;
    store.execute(addNode({ ...node, x: Math.round(pos.x), y: Math.round(pos.y) }));
    setSelected(id);
    setFlowNodes((prev) => prev.map((n) => ({ ...n, selected: n.id === id })));
  }, [store, flow]);

  const makeKind = useCallback((kind: Exclude<NodeKind, 'widget'>) => (id: string): BlueprintNode | undefined => {
    const r = newNodeConfig(kind, store.getState().doc, context);
    return 'config' in r ? { id, kind, x: 0, y: 0, ...r.config } : undefined;
  }, [store, context]);
  const makeWidget = useCallback((ref: string) => (id: string): BlueprintNode => ({ id, kind: 'widget', ref, x: 0, y: 0 }), []);

  const onDragOver = (e: DragEvent) => {
    if (e.dataTransfer.types.includes(DRAG_TYPE)) { e.preventDefault(); e.dataTransfer.dropEffect = 'copy'; }
  };
  const onDrop = (e: DragEvent) => {
    const raw = e.dataTransfer.getData(DRAG_TYPE);
    if (!raw) return;
    e.preventDefault();
    const at = flow.screenToFlowPosition({ x: e.clientX, y: e.clientY });
    const [what, value] = raw.split(':') as [string, string];
    if (what === 'kind') add(makeKind(value as Exclude<NodeKind, 'widget'>), at);
    else if (what === 'widget') add(makeWidget(value), at);
  };

  const current = nodes.find((n) => n.id === selected);

  return (
    <div style={{ gridColumn: '1 / -1', display: 'grid', gridTemplateColumns: '232px 1fr 288px', minHeight: 0 }}>
      <Paleta doc={doc} context={context} chrome={chrome}
        onKind={(k) => add(makeKind(k))} onWidget={(ref) => add(makeWidget(ref))} />
      <div data-testid="blueprint-canvas" role="application" aria-label={t('blueprint.canvas', { nome: doc.name })}
        // Tema claro ou escuro: a versão 13 resolve as cores por light-dark() a partir do color-scheme.
        style={{ minHeight: 0, height: '100%', position: 'relative', colorScheme: scheme }} onDragOver={onDragOver} onDrop={onDrop}>
        <ReactFlow<FlowNode, FlowEdge> nodes={flowNodes} edges={flowEdges} nodeTypes={NODE_TYPES}
          onNodesChange={onNodesChange} onEdgesChange={onEdgesChange} onConnect={onConnect} onConnectEnd={onConnectEnd}
          isValidConnection={isValidConnection} onNodeDragStop={onNodeDragStop} onDelete={onDelete}
          onSelectionChange={({ nodes: s }) => setSelected(s.length === 1 ? s[0]!.id : undefined)}
          deleteKeyCode={['Delete', 'Backspace']} minZoom={0.25} maxZoom={2} fitView={nodes.length > 0}
          fitViewOptions={{ maxZoom: 1, padding: 0.2 }}>
          <Background />
          <Controls showInteractive={false} />
        </ReactFlow>
      </div>
      <aside data-testid="blueprint-props" style={{ borderLeft: '1px solid var(--mantine-color-default-border)', overflow: 'auto', minHeight: 0 }}>
        <Stack p="xs" gap="xs">
          {notice && <Text size="sm" role="alert" c={chrome.negative}>{notice}</Text>}
          {current
            ? <Propriedades node={current} data={flowNodes.find((n) => n.id === current.id)?.data}
                onRemove={() => { store.execute(removeElements([current.id], [])); setSelected(undefined); }} />
            : <Resumo nodes={nodes.length} edges={edges.length} orphans={[...orphans]} chrome={chrome}
                onGoTo={(id) => {
                  setSelected(id);
                  setFlowNodes((prev) => prev.map((n) => ({ ...n, selected: n.id === id })));
                  const n = nodes.find((x) => x.id === id);
                  if (n) void flow.setCenter(n.x + NODE_WIDTH / 2, n.y + HEADER, { duration: 200 });
                }} />}
        </Stack>
      </aside>
    </div>
  );
}

const NoDoBlueprint = memo(function NoDoBlueprint({ id, data, selected }: NodeProps<FlowNode>) {
  const { i18n } = useArchBoard();
  const { chrome } = data;
  const rows = Math.max(data.inputs.length, data.outputs.length);
  const border = data.orphan ? chrome.negative : selected ? chrome.primary : 'var(--mantine-color-default-border)';
  return (
    <div data-testid={`node-${id}`} data-kind={data.node.kind} data-orphan={data.orphan || undefined}
      style={{ width: NODE_WIDTH, minHeight: HEADER + rows * PORT_ROW + 6, borderRadius: 8, background: chrome.surface ?? 'var(--mantine-color-body)',
        color: chrome.text, border: `${selected || data.orphan ? 2 : 1}px solid ${border}`, boxSizing: 'border-box', fontSize: 12 }}>
      <div style={{ padding: '6px 10px 4px' }}>
        <Group gap={6} wrap="nowrap" justify="space-between">
          <Text size="xs" c={chrome.dimmed} ff="monospace">{i18n.t(`blueprint.tipo.${data.node.kind}`)}</Text>
          {data.orphan && <Badge size="xs" color="red" variant="light">{i18n.t('blueprint.orfao')}</Badge>}
        </Group>
        <Text size="sm" fw={600} truncate>{data.title}</Text>
        <Text size="xs" c={chrome.dimmed} ff="monospace" truncate>{data.summary}</Text>
      </div>
      {data.inputs.map((p, i) => (
        <Porta key={`in-${p.name}`} id={id} name={p.name} label={p.label} type="target" top={HEADER + 8 + i * PORT_ROW} chrome={chrome} />
      ))}
      {data.outputs.map((p, i) => (
        <Porta key={`out-${p.name}`} id={id} name={p.name} label={p.label} type="source" top={HEADER + 8 + i * PORT_ROW} chrome={chrome} />
      ))}
    </div>
  );
});

function Porta({ id, name, label, type, top, chrome }: { id: string; name: string; label: string; type: 'source' | 'target'; top: number; chrome: ThemeTokens }) {
  const left = type === 'target';
  return (
    <>
      <Handle id={name} type={type} position={left ? Position.Left : Position.Right} data-testid={`port-${id}-${name}`}
        style={{ top, width: 10, height: 10, background: chrome.primary }} />
      <span style={{ position: 'absolute', top: top - 8, [left ? 'left' : 'right']: 10, fontSize: 11, color: chrome.dimmed, whiteSpace: 'nowrap' }}>
        {label}
      </span>
    </>
  );
}

const NODE_TYPES = { bp: NoDoBlueprint };

function Paleta({ doc, context, chrome, onKind, onWidget }: {
  doc: Dashboard; context: NodeContext; chrome: ThemeTokens;
  onKind: (k: Exclude<NodeKind, 'widget'>) => void; onWidget: (ref: string) => void;
}) {
  const { i18n, widgets: registry } = useArchBoard();
  const t = i18n.t;
  const drag = (e: DragEvent, value: string) => { e.dataTransfer.setData(DRAG_TYPE, value); e.dataTransfer.effectAllowed = 'copy'; };
  const widgets = (doc.widgets ?? []).filter((w) => w.popupOnly !== true || w.type === 'group');
  return (
    <aside data-testid="blueprint-palette" style={{ borderRight: '1px solid var(--mantine-color-default-border)', overflow: 'auto', minHeight: 0 }}>
      <Stack p="xs" gap={4}>
        <Text size="xs" fw={600} c={chrome.dimmed} tt="uppercase">{t('blueprint.paleta.nos')}</Text>
        {NODE_KINDS.map((k) => {
          const kind = k as Exclude<NodeKind, 'widget'>;
          const r = newNodeConfig(kind, doc, context);
          const missing = 'missing' in r ? t(r.missing) : undefined;
          const button = (
            <Button key={k} size="compact-sm" variant="default" justify="flex-start" fullWidth disabled={!!missing}
              data-testid={`palette-${k}`} draggable={!missing} onDragStart={(e) => drag(e, `kind:${k}`)} onClick={() => onKind(kind)}>
              {t(`blueprint.tipo.${k}`)}
            </Button>
          );
          return missing ? <Tooltip key={k} label={missing}><div>{button}</div></Tooltip> : button;
        })}
        <Text size="xs" fw={600} c={chrome.dimmed} tt="uppercase" mt="sm">{t('blueprint.paleta.widgets')}</Text>
        {widgets.length === 0 && <Text size="xs" c={chrome.dimmed}>{t('blueprint.paleta.sem-widgets')}</Text>}
        {widgets.map((w) => {
          const def = registry.get(w.type);
          return (
            <Button key={w.id} size="compact-sm" variant="subtle" justify="flex-start" fullWidth data-testid={`palette-widget-${w.id}`}
              draggable onDragStart={(e) => drag(e, `widget:${w.id}`)} onClick={() => onWidget(w.id)}>
              <Text size="sm" truncate>{w.name || (def ? resolveText(def.name, i18n) : w.type)}</Text>
            </Button>
          );
        })}
      </Stack>
    </aside>
  );
}

function Propriedades({ node, data, onRemove }: { node: BlueprintNode; data: NodeData | undefined; onRemove: () => void }) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  return (
    <Stack gap={6}>
      <Text size="sm" fw={600}>{`${data?.title ?? ''} · ${node.id}`}</Text>
      <Text size="xs" ff="monospace">{t(`blueprint.tipo.${node.kind}`)}</Text>
      {data?.summary && <Text size="xs" ff="monospace">{data.summary}</Text>}
      {data?.orphan && <Text size="xs" role="alert" c={data.chrome.negative}>{t('blueprint.aviso.orfao')}</Text>}
      <Text size="xs" fw={600}>{t('blueprint.entradas')}</Text>
      <Text size="xs">{data?.inputs.map((p) => p.label).join(', ') || '—'}</Text>
      <Text size="xs" fw={600}>{t('blueprint.saidas')}</Text>
      <Text size="xs">{data?.outputs.map((p) => p.label).join(', ') || '—'}</Text>
      <Group><Button size="compact-xs" variant="default" color="red" onClick={onRemove}>{t('editor.acao.excluir')}</Button></Group>
    </Stack>
  );
}

function Resumo({ nodes, edges, orphans, chrome, onGoTo }: { nodes: number; edges: number; orphans: string[]; chrome: ThemeTokens; onGoTo: (id: string) => void }) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  return (
    <Stack gap={6}>
      <Text size="sm" fw={600}>{t('blueprint.resumo.titulo')}</Text>
      <Text size="xs" data-testid="blueprint-count">{t('blueprint.resumo.contagem', { nos: nodes, ligacoes: edges })}</Text>
      {nodes === 0 && <Text size="xs" c={chrome.dimmed}>{t('blueprint.resumo.vazio')}</Text>}
      {orphans.length > 0 && (
        <Stack gap={2} role="alert">
          <Text size="xs" c={chrome.negative}>{t('blueprint.aviso.orfaos', { n: orphans.length })}</Text>
          {orphans.map((id) => <Button key={id} size="compact-xs" variant="subtle" color="red" justify="flex-start" onClick={() => onGoTo(id)}>{id}</Button>)}
        </Stack>
      )}
    </Stack>
  );
}
