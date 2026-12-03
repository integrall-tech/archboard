// Spike da tarefa 3.1 do add-blueprint (ADR-010): @xyflow/react 13 com React 19 e Mantine 9, em StrictMode,
// num navegador. Nós próprios com portas nomeadas, ligação, arrastar, zoom e exclusão. Página só de teste.
import { StrictMode, useCallback, useEffect } from 'react';
import { createRoot } from 'react-dom/client';
import { MantineProvider, Badge, Text } from '@mantine/core';
import {
  ReactFlow, Background, Controls, Handle, Position, addEdge, useEdgesState, useNodesState,
  type Connection, type Edge, type Node, type NodeProps,
} from '@xyflow/react';
import '@mantine/core/styles.css';
import '@xyflow/react/dist/style.css';

type Dados = { kind: string; titulo: string; entradas: string[]; saidas: string[] };
type No = Node<Dados, 'no'>;

declare global {
  interface Window { __ligacoes: string[]; __recusadas: string[]; __posicoes: Record<string, { x: number; y: number }> }
}
window.__ligacoes = [];
window.__recusadas = [];
window.__posicoes = {};

function NoDoBlueprint({ id, data, selected }: NodeProps<No>) {
  return (
    <div data-testid={`node-${id}`} style={{ width: 200, padding: 8, borderRadius: 8, background: 'white',
      border: `${selected ? 2 : 1}px solid ${selected ? '#1c7ed6' : '#ced4da'}` }}>
      <Badge size="xs" variant="light">{data.kind}</Badge>
      <Text size="sm" fw={600}>{data.titulo}</Text>
      {data.entradas.map((p, i) => (
        <Handle key={p} id={p} type="target" position={Position.Left} data-testid={`porta-${id}-${p}`}
          style={{ top: 20 + i * 16 }} />
      ))}
      {data.saidas.map((p, i) => (
        <Handle key={p} id={p} type="source" position={Position.Right} data-testid={`porta-${id}-${p}`}
          style={{ top: 20 + i * 16 }} />
      ))}
    </div>
  );
}

const tipos = { no: NoDoBlueprint };

const inicio: No[] = [
  { id: 'n1', type: 'no', position: { x: 30, y: 60 }, data: { kind: 'widget', titulo: 'Ranking', entradas: ['recarregar'], saidas: ['select'] } },
  { id: 'n2', type: 'no', position: { x: 320, y: 60 }, data: { kind: 'condition', titulo: 'Condição', entradas: ['in'], saidas: ['true', 'false'] } },
  { id: 'n3', type: 'no', position: { x: 620, y: 60 }, data: { kind: 'transform', titulo: 'Transformar', entradas: ['in'], saidas: ['out'] } },
  { id: 'n4', type: 'no', position: { x: 320, y: 260 }, data: { kind: 'timer', titulo: 'Temporizador', entradas: ['start', 'stop'], saidas: ['tick'] } },
];
const ligacoesIniciais: Edge[] = [{ id: 'e1', source: 'n1', sourceHandle: 'select', target: 'n2', targetHandle: 'in' }];

/** Ciclo sem timer: o destino já alcança a origem por caminhos que não passam por timer. */
function criaCiclo(nos: No[], ligacoes: Edge[], c: Connection): boolean {
  const kind = (id: string) => nos.find((n) => n.id === id)?.data.kind;
  if (kind(c.source) === 'timer' || kind(c.target) === 'timer') return false;
  const visitados = new Set<string>();
  const pilha = [c.target];
  while (pilha.length) {
    const v = pilha.pop()!;
    if (v === c.source) return true;
    if (visitados.has(v) || kind(v) === 'timer') continue;
    visitados.add(v);
    ligacoes.filter((e) => e.source === v).forEach((e) => pilha.push(e.target));
  }
  return false;
}

function Spike() {
  const [nos, , aoMudarNos] = useNodesState<No>(inicio);
  const [ligacoes, setLigacoes, aoMudarLigacoes] = useEdgesState<Edge>(ligacoesIniciais);
  useEffect(() => { nos.forEach((x) => { window.__posicoes[x.id] = x.position; }); }, [nos]);
  const aoLigar = useCallback((c: Connection) => {
    window.__ligacoes.push(`${c.source}:${c.sourceHandle}->${c.target}:${c.targetHandle}`);
    setLigacoes((e) => addEdge(c, e));
  }, []);
  const valida = useCallback((c: Connection | Edge) => {
    const con = c as Connection;
    const ok = !criaCiclo(nos, ligacoes, con);
    if (!ok) window.__recusadas.push(`${con.source}->${con.target}`);
    return ok;
  }, [nos, ligacoes]);
  return (
    <div data-testid="blueprint-canvas" style={{ width: 1000, height: 500 }}>
      <ReactFlow nodes={nos} edges={ligacoes} nodeTypes={tipos} onNodesChange={aoMudarNos}
        onEdgesChange={aoMudarLigacoes} onConnect={aoLigar} isValidConnection={valida}
        deleteKeyCode={['Delete', 'Backspace']} minZoom={0.25} maxZoom={2} proOptions={{ hideAttribution: false }}>
        <Background />
        <Controls />
      </ReactFlow>
      <output data-testid="contagem">{`${nos.length} nós, ${ligacoes.length} ligações`}</output>
    </div>
  );
}

createRoot(document.getElementById('raiz')!).render(
  <StrictMode>
    <MantineProvider><Spike /></MantineProvider>
  </StrictMode>,
);
