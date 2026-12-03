// Painel de propriedades do nó do blueprint (add-blueprint, tarefa 3.4; spec blueprint, "Expressões restritas"):
// configuração de cada tipo de nó, expressões validadas ao digitar e ligações pelo teclado. Só valor válido vira
// comando: o núcleo recusa salvar nó inválido, e o salvamento automático pararia no erro.
import { useEffect, useId, useMemo, useState } from 'react';
import { Button, Group, MultiSelect, NumberInput, SegmentedControl, Select, Stack, Text, TextInput, Textarea } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { ThemeTokens } from '../../contrato/widget';
import type { Dashboard } from '../../modelo';
import { validar, type Limites } from '../../blueprint/expressoes';
import { closesCycle, splitEnd, type BlueprintNode, type NodeContext } from '../../blueprint/grafo';
import type { EditorStore } from '../store';
import { connect, removeElements, updateNode } from './comandos';

/** O que o painel precisa saber de cada nó do grafo: título e portas com rótulo. */
export interface NodeInfo {
  title: string;
  inputs: { name: string; label: string }[];
  outputs: { name: string; label: string }[];
}

interface Props {
  store: EditorStore;
  doc: Dashboard;
  node: BlueprintNode;
  info: ReadonlyMap<string, NodeInfo>;
  context: NodeContext;
  limits: Limites;
  chrome: ThemeTokens;
  orphan: boolean;
  onRemove: () => void;
}

export function Propriedades({ store, doc, node, info, context, limits, chrome, orphan, onRemove }: Props) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const me = info.get(node.id);
  const set = (patch: Partial<BlueprintNode>) => store.execute(updateNode(node.id, patch));
  const widgets = doc.widgets ?? [];
  const widgetOptions = widgets.map((w) => ({ value: w.id, label: w.name || w.id }));

  return (
    <Stack gap={8} data-testid="node-props">
      <Text size="sm" fw={600}>{`${me?.title ?? ''} · ${node.id}`}</Text>
      <Text size="xs" ff="monospace">{t(`blueprint.tipo.${node.kind}`)}</Text>
      {orphan && <Text size="xs" role="alert" c={chrome.negative}>{t('blueprint.aviso.orfao')}</Text>}

      {(node.kind === 'widget' || node.kind === 'stream') && (
        <Select size="xs" label={t('blueprint.campo.widget')} data-testid="prop-ref" allowDeselect={false}
          data={node.kind === 'stream' ? widgetOptions.filter((o) => widgets.find((w) => w.id === o.value)?.data?.dataset) : widgetOptions}
          value={node.ref ?? null} onChange={(v) => { if (v) set({ ref: v }); }} />
      )}

      {(node.kind === 'condition' || node.kind === 'transform') && (
        <CampoDeExpressao key={`${node.id}-expr`} label={t('blueprint.campo.expressao')} value={node.expr ?? ''} required limits={limits}
          chrome={chrome} testid="prop-expr" onCommit={(expr) => set({ expr })} />
      )}

      {node.kind === 'variable' && (<>
        <Select size="xs" label={t('blueprint.campo.variavel')} data-testid="prop-key" allowDeselect={false}
          data={(doc.variables ?? []).map((v) => v.key)} value={node.key ?? null} onChange={(v) => { if (v) set({ key: v }); }} />
        <CampoDeExpressao key={`${node.id}-expr`} label={t('blueprint.campo.expressao-opcional')} value={node.expr ?? ''} limits={limits}
          chrome={chrome} testid="prop-expr" onCommit={(expr) => set({ expr: expr === '' ? undefined : expr })} />
      </>)}

      {node.kind === 'timer' && (
        <Intervalo value={node.intervalSeconds ?? context.minRefreshSeconds} min={Math.ceil(context.minRefreshSeconds)} chrome={chrome}
          onCommit={(intervalSeconds) => set({ intervalSeconds })} />
      )}

      {node.kind === 'visibility' && (
        <MultiSelect size="xs" label={t('blueprint.campo.widgets-afetados')} data-testid="prop-targets" data={widgetOptions}
          value={node.targets ?? []} onChange={(v) => { if (v.length > 0) set({ targets: v }); }}
          description={t('blueprint.campo.ao-menos-um')} />
      )}

      {(node.kind === 'popup' || node.kind === 'navigate') && (
        <Destino node={node} doc={doc} context={context} limits={limits} chrome={chrome} onChange={(target) => set({ target })} />
      )}

      <Ligacoes store={store} doc={doc} node={node} info={info} chrome={chrome} />

      <Group><Button size="compact-xs" variant="default" color="red" onClick={onRemove}>{t('editor.acao.excluir')}</Button></Group>
    </Stack>
  );
}

/** Campo de expressão: valida a cada tecla; grava ao sair do campo ou com Enter, só se válida. */
export function CampoDeExpressao({ label, value, required = false, limits, chrome, testid, onCommit }: {
  label: string; value: string; required?: boolean; limits: Limites; chrome: ThemeTokens; testid: string; onCommit: (v: string) => void;
}) {
  const { i18n } = useArchBoard();
  const [text, setText] = useState(value);
  useEffect(() => { setText(value); }, [value]);
  const error = useMemo(() => {
    if (text.trim() === '') return required ? i18n.t('blueprint.expressao.obrigatoria') : undefined;
    const e = validar(text, limits);
    if (!e) return undefined;
    return i18n.t('blueprint.expressao.invalida', { motivo: i18n.t(`blueprint.expressao.motivo.${e.motivo}`), posicao: (e.posicao ?? 0) + 1 });
  }, [text, required, limits, i18n]);
  const commit = () => { if (!error && text.trim() !== value) onCommit(text.trim()); };
  return (
    <Stack gap={2}>
      <Textarea size="xs" label={label} value={text} autosize minRows={1} maxRows={4} data-testid={testid} spellCheck={false}
        styles={{ input: { fontFamily: 'monospace' } }} error={error} data-invalid={error ? 'true' : undefined}
        onChange={(e) => setText(e.currentTarget.value)} onBlur={commit}
        onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); commit(); } if (e.key === 'Escape') setText(value); }} />
      {!error && text.trim() !== '' && <Text size="xs" c={chrome.positive}>{i18n.t('blueprint.expressao.valida')}</Text>}
    </Stack>
  );
}

function Intervalo({ value, min, chrome, onCommit }: { value: number; min: number; chrome: ThemeTokens; onCommit: (v: number) => void }) {
  const { i18n } = useArchBoard();
  const [n, setN] = useState<number | string>(value);
  useEffect(() => { setN(value); }, [value]);
  const num = typeof n === 'number' ? n : Number(n);
  const error = !Number.isInteger(num) || num < min ? i18n.t('blueprint.campo.intervalo-minimo', { min }) : undefined;
  return (
    <NumberInput size="xs" label={i18n.t('blueprint.campo.intervalo')} data-testid="prop-interval" min={min} step={1} allowDecimal={false} clampBehavior="none"
      value={n} onChange={setN} error={error} suffix=" s" styles={{ error: { color: chrome.negative } }}
      onBlur={() => { if (!error && num !== value) onCommit(num); }} />
  );
}

type Target = NonNullable<BlueprintNode['target']>;

/** Destino de popup (grupo ou painel por slot) e de navigate (rota do hospedeiro ou painel por slot). */
function Destino({ node, doc, context, limits, chrome, onChange }: {
  node: BlueprintNode; doc: Dashboard; context: NodeContext; limits: Limites; chrome: ThemeTokens; onChange: (t: Target) => void;
}) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const target = node.target ?? { type: node.kind === 'popup' ? 'group' : 'route' };
  const groups = (doc.widgets ?? []).filter((w) => w.type === 'group' && w.popupOnly === true);
  const types: Target['type'][] = node.kind === 'popup' ? ['group', 'dashboard'] : ['route', 'dashboard'];
  // Troca de tipo só quando o novo destino já nasce válido.
  const first = (type: Target['type']): Target | undefined =>
    type === 'group' ? (groups[0] && { type, ref: groups[0].id })
      : type === 'route' ? (context.routes[0] !== undefined ? { type, route: context.routes[0] } : undefined)
        : (context.slots[0] !== undefined ? { type, slot: context.slots[0] } : undefined);
  const exprKey = target.type === 'route' ? 'params' : 'variables';
  return (
    <Stack gap={6}>
      <SegmentedControl size="xs" data-testid="prop-target-type" value={target.type}
        data={types.map((ty) => ({ value: ty, label: t(`blueprint.destino.${ty}`), disabled: ty !== target.type && !first(ty) }))}
        onChange={(v) => { const n = first(v as Target['type']); if (n) onChange(n); }} />
      {target.type === 'group' && (
        <Select size="xs" label={t('blueprint.destino.grupo')} data-testid="prop-group" allowDeselect={false}
          data={groups.map((g) => ({ value: g.id, label: g.name || g.id }))} value={target.ref ?? null}
          onChange={(v) => { if (v) onChange({ ...target, ref: v }); }} />
      )}
      {target.type === 'route' && (
        <Select size="xs" label={t('blueprint.destino.rota')} data-testid="prop-route" allowDeselect={false}
          data={[...context.routes]} value={target.route ?? null} onChange={(v) => { if (v) onChange({ ...target, route: v }); }}
          description={t('blueprint.destino.rotas-do-hospedeiro')} />
      )}
      {target.type === 'dashboard' && (
        <Select size="xs" label={t('blueprint.destino.slot')} data-testid="prop-slot" allowDeselect={false}
          data={[...context.slots]} value={target.slot ?? null} onChange={(v) => { if (v) onChange({ ...target, slot: v }); }} />
      )}
      {target.type !== 'group' && (
        <Pares title={t(target.type === 'route' ? 'blueprint.destino.parametros' : 'blueprint.destino.variaveis')}
          values={(target[exprKey] as Record<string, string> | undefined) ?? {}} limits={limits} chrome={chrome}
          onChange={(m) => {
            const { [exprKey]: _old, ...rest } = target;
            onChange(Object.keys(m).length > 0 ? { ...rest, type: target.type, [exprKey]: m } : { ...rest, type: target.type });
          }} />
      )}
    </Stack>
  );
}

/** Pares nome → expressão (parâmetros da rota, variáveis do painel aberto). */
function Pares({ title, values, limits, chrome, onChange }: {
  title: string; values: Record<string, string>; limits: Limites; chrome: ThemeTokens; onChange: (m: Record<string, string>) => void;
}) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const [name, setName] = useState('');
  const valid = /^[A-Za-z_][A-Za-z0-9_.-]*$/.test(name) && !(name in values);
  return (
    <Stack gap={4}>
      <Text size="xs" fw={600}>{title}</Text>
      {Object.entries(values).map(([k, v]) => (
        <Group key={k} gap={4} align="flex-end" wrap="nowrap">
          <div style={{ flex: 1 }}>
            <CampoDeExpressao label={k} value={v} required limits={limits} chrome={chrome} testid={`prop-pair-${k}`}
              onCommit={(expr) => onChange({ ...values, [k]: expr })} />
          </div>
          <Button size="compact-xs" variant="subtle" color="red" aria-label={t('blueprint.par.remover', { nome: k })}
            onClick={() => { const { [k]: _x, ...rest } = values; onChange(rest); }}>×</Button>
        </Group>
      ))}
      <Group gap={4} align="flex-end" wrap="nowrap">
        <TextInput size="xs" style={{ flex: 1 }} label={t('blueprint.par.nome')} value={name} data-testid="prop-pair-new"
          onChange={(e) => setName(e.currentTarget.value)} />
        <Button size="compact-xs" variant="default" disabled={!valid}
          onClick={() => { onChange({ ...values, [name]: 'valor' }); setName(''); }}>{t('blueprint.par.acrescentar')}</Button>
      </Group>
    </Stack>
  );
}

/** Ligações do nó: as que saem dele, com exclusão, e uma nova pelo teclado (alternativa ao arrasto). */
function Ligacoes({ store, doc, node, info, chrome }: {
  store: EditorStore; doc: Dashboard; node: BlueprintNode; info: ReadonlyMap<string, NodeInfo>; chrome: ThemeTokens;
}) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const id = useId();
  const me = info.get(node.id);
  const nodes = doc.blueprint?.nodes ?? [];
  const edges = doc.blueprint?.edges ?? [];
  const [out, setOut] = useState<string | null>(me?.outputs[0]?.name ?? null);
  const [to, setTo] = useState<string | null>(null);
  useEffect(() => { setOut(me?.outputs[0]?.name ?? null); setTo(null); }, [node.id, me?.outputs]);

  const name = (end: string) => {
    const s = splitEnd(end);
    if (!s) return end;
    const n = info.get(s.node);
    const port = [...(n?.inputs ?? []), ...(n?.outputs ?? [])].find((p) => p.name === s.port)?.label ?? s.port;
    return `${n?.title ?? s.node} · ${port}`;
  };
  const mine = edges.map((e, i) => ({ e, i })).filter(({ e }) => splitEnd(e.from)?.node === node.id || splitEnd(e.to)?.node === node.id);
  const destinations = nodes.filter((n) => !closesCycle(nodes, edges, node.id, n.id)).flatMap((n) =>
    (info.get(n.id)?.inputs ?? []).map((p) => ({ value: `${n.id}:${p.name}`, label: `${info.get(n.id)?.title ?? n.id} · ${p.label}` })))
    .filter((d) => !edges.some((e) => e.from === `${node.id}:${out}` && e.to === d.value));

  return (
    <Stack gap={4} aria-labelledby={`${id}-t`}>
      <Text size="xs" fw={600} id={`${id}-t`}>{t('blueprint.ligacoes.titulo')}</Text>
      {mine.length === 0 && <Text size="xs" c={chrome.dimmed}>{t('blueprint.ligacoes.nenhuma')}</Text>}
      {mine.map(({ e, i }) => (
        <Group key={`${e.from}->${e.to}`} gap={4} wrap="nowrap" data-testid="prop-edge">
          <Text size="xs" style={{ flex: 1 }}>{`${name(e.from)} → ${name(e.to)}`}</Text>
          <Button size="compact-xs" variant="subtle" color="red" aria-label={t('blueprint.ligacoes.remover', { ligacao: `${name(e.from)} → ${name(e.to)}` })}
            onClick={() => store.execute(removeElements([], [i]))}>×</Button>
        </Group>
      ))}
      {me && me.outputs.length > 0 && (
        <Stack gap={4}>
          <Select size="xs" label={t('blueprint.ligacoes.saida')} data-testid="prop-edge-out" allowDeselect={false}
            data={me.outputs.map((p) => ({ value: p.name, label: p.label }))} value={out} onChange={setOut} />
          <Select size="xs" label={t('blueprint.ligacoes.destino')} data-testid="prop-edge-to" searchable
            data={destinations} value={to} onChange={setTo} nothingFoundMessage={t('blueprint.ligacoes.sem-destino')} />
          <Group><Button size="compact-xs" variant="default" data-testid="prop-edge-add" disabled={!out || !to}
            onClick={() => { if (out && to) { store.execute(connect(`${node.id}:${out}`, to)); setTo(null); } }}>
            {t('blueprint.ligacoes.ligar')}
          </Button></Group>
        </Stack>
      )}
    </Stack>
  );
}
