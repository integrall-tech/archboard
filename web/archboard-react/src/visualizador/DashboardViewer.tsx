// Visualizador de painel (tarefas 3.1 a 3.5; spec viewer). Exibe uma publicação a partir do id ou do
// slot, sem estado global: cliente, variáveis, dados e atualização são desta instância.
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react';
import { Badge, Button, Center, Group, Loader, Modal, Stack, Text, useMantineTheme } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { DataResponse, Release } from '../api/tipos';
import type { WidgetData } from '../contrato/widget';
import type { Dashboard, DashboardWidget } from '../modelo';
import { WidgetFrame } from '../widget/WidgetFrame';
import { resolveTheme } from '../tema/resolver';
import { DataScheduler, planCalls, type CallEntry, type DataCall } from './agendador';
import { useAutoRefresh } from './atualizacao';
import { gridWidgets } from './grade';
import { Grade, GradeInterna, StructureProvider, WidgetIdProvider } from './estrutura';
import { resolveParams, urlValues, winningValues, type VariableValues } from './variaveis';
import { isoDate } from './periodo';
import { BarraDeFiltros, optionsOf } from './filtros';
import { applyInteraction } from './interacoes';
import { BotaoExportar } from '../exportar/BotaoExportar';
import { exportEnabled, useViewerSettings } from '../exportar/useViewerSettings';
import { useBlueprintMotor } from './blueprint';
import type { MotorLog, NavigateRequest, PopupRequest } from '../blueprint/motor';
import type { EditorSettings } from '../api/tipos';
import { CanvasInterno, canvasWidgets, fundoCss, TelaFixa, useCursorOculto, useTelaCheia } from './canvas';
import { StreamChannels, type ChannelState } from './tempoReal';
import { cardStyle, semMoldura, widgetTheme } from './estilo';

const dateOf = (iso: string) => { const [y, m, d] = iso.split('-').map(Number); return new Date(y!, m! - 1, d!); };

/** Maior `schemaVersion` que este visualizador conhece (ADR-012). */
export const SUPPORTED_SCHEMA_VERSION = 1;

export interface DashboardViewerProps {
  /** Publicação a exibir. */
  releaseId?: string;
  /** Ou o slot do hospedeiro; o servidor escolhe a publicação para o usuário (RFC-004, seção 3). */
  slot?: string;
  /** Valores de variáveis vindos do hospedeiro (RFC-004, seção 1.1), sobre os padrões do painel. */
  variables?: VariableValues;
  /** Eventos emitidos pelos widgets. */
  onEvent?: (widgetId: string, event: string, payload?: unknown) => void;
  /**
   * Navegação pedida por um nó `navigate` do blueprint (RFC-004, seção 1.3): rota do hospedeiro com parâmetros, ou
   * outro painel por slot. O visualizador não navega sozinho; sem a propriedade, o pedido é ignorado.
   */
  onNavigate?: (request: NavigateRequest) => void;
}

type Load =
  | { status: 'loading' }
  | { status: 'error'; error: unknown }
  | { status: 'ready'; release: Release };

interface ViewerVariables {
  values: VariableValues;
  setVariable: (key: string, value: unknown) => void;
}

const VariablesContext = createContext<ViewerVariables | null>(null);

/** Variáveis do visualizador mais próximo: para controles e filtros dentro do painel. */
export function useDashboardVariables(): ViewerVariables {
  const ctx = useContext(VariablesContext);
  if (!ctx) throw new Error('archboard.viewer-missing');
  return ctx;
}

/** Mesmo valor em JSON: evita refazer o painel quando o hospedeiro passa um objeto novo igual. */
export function useStable<T>(value: T): T {
  const ref = useRef(value);
  if (JSON.stringify(ref.current) !== JSON.stringify(value)) ref.current = value;
  return ref.current;
}

export function DashboardViewer({ releaseId, slot, variables, onEvent, onNavigate }: DashboardViewerProps) {
  const { api, i18n } = useArchBoard();
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoad({ status: 'loading' });
    const request = releaseId !== undefined
      ? api.getRelease(releaseId, { signal: controller.signal })
      : api.getReleaseInSlot(slot ?? '', { signal: controller.signal });
    request.then(
      (release) => { if (!controller.signal.aborted) setLoad({ status: 'ready', release }); },
      (error) => { if (!controller.signal.aborted) setLoad({ status: 'error', error }); },
    );
    return () => controller.abort();
  }, [api, releaseId, slot, attempt]);

  let body;
  if (load.status === 'loading') {
    body = <Center p="xl"><Loader aria-label={i18n.t('visualizador.carregando')} /></Center>;
  } else if (load.status === 'error') {
    body = (
      <Center p="xl">
        <Stack align="center" gap="xs" role="alert">
          <Text fw={500}>{i18n.t('visualizador.erro-ao-carregar')}</Text>
          <Text size="sm" c="dimmed">{problemMessage(load.error, i18n.t)}</Text>
          <Button size="xs" variant="light" onClick={() => setAttempt((n) => n + 1)}>{i18n.t('widget.tentar-de-novo')}</Button>
        </Stack>
      </Center>
    );
  } else {
    body = <Painel release={load.release} hostVariables={variables} onEvent={onEvent} onNavigate={onNavigate} />;
  }
  return <div data-screen="viewer" data-state={load.status}>{body}</div>;
}

function Aviso({ texto }: { texto: string }) {
  return <Center p="xl"><Text role="alert" ta="center">{texto}</Text></Center>;
}

interface PainelProps {
  release: Release;
  hostVariables: VariableValues | undefined;
  onEvent: DashboardViewerProps['onEvent'];
  onNavigate: DashboardViewerProps['onNavigate'];
}

function Painel({ release, hostVariables, onEvent, onNavigate }: PainelProps) {
  const viewerSettings = useViewerSettings();
  const doc = release.document;
  const { i18n } = useArchBoard();
  // Tarefa 3.5: versão do formato mais nova que a conhecida é recusada com mensagem.
  if (typeof doc?.schemaVersion !== 'number' || doc.schemaVersion > SUPPORTED_SCHEMA_VERSION) {
    return <Aviso texto={i18n.t('visualizador.versao-esquema', { version: String(doc?.schemaVersion), known: SUPPORTED_SCHEMA_VERSION })} />;
  }
  // Grade e canvas livre (ADR-004); outro modo não é conhecido por esta versão.
  if (doc.layout?.mode !== 'grid' && doc.layout?.mode !== 'canvas') {
    return <Aviso texto={i18n.t('visualizador.modo-desconhecido', { mode: String(doc.layout?.mode) })} />;
  }
  return <PainelEmGrade source={{ releaseId: release.id }} releaseNumber={release.number} doc={doc} hostVariables={hostVariables} onEvent={onEvent} onNavigate={onNavigate}
    exportable={exportEnabled(viewerSettings)} viewerSettings={viewerSettings} />;
}

function refreshLabel(seconds: number, t: (k: string, p?: Record<string, string | number>) => string): string {
  return seconds % 60 === 0 ? t('visualizador.atualiza-minutos', { n: seconds / 60 }) : t('visualizador.atualiza-segundos', { n: seconds });
}

function toWidgetData(entry: CallEntry | undefined, t: (k: string, p?: Record<string, string | number>) => string): WidgetData {
  if (!entry || entry.status === 'loading') return { status: 'loading' };
  if (entry.status === 'error') {
    const code = (entry.error as { code?: string })?.code ?? 'client.unknown';
    return { status: 'error', error: { code, message: problemMessage(entry.error, t) }, updatedAt: entry.updatedAt };
  }
  const r: DataResponse = entry.response;
  if (r.rows.length === 0) return { status: 'empty', fields: r.fields, rows: [], updatedAt: entry.updatedAt };
  return { status: 'ready', fields: r.fields, rows: r.rows, updatedAt: entry.updatedAt, truncated: r.meta?.truncated };
}

const NO_DATA: WidgetData = { status: 'none' };

/** Código com que /data recusa um dataset de tempo real (RFC-002, seção 8). */
const STREAM_WRONG_TYPE = 'dataset.stream.wrong-type';

/** Estado do canal como dados do widget, com o indicador de tempo real. */
function channelData(c: ChannelState | undefined, t: (k: string, p?: Record<string, string | number>) => string): WidgetData {
  if (!c) return { status: 'loading', live: { state: 'connecting', sampled: false } };
  if (c.status === 'error') {
    const code = (c.error as { code?: string })?.code ?? 'client.unknown';
    return { status: 'error', error: { code, message: problemMessage(c.error, t) } };
  }
  const live = { state: c.status === 'connecting' ? 'connecting' : c.status, sampled: c.sampled } as const;
  if (!c.received) return { status: 'loading', live };
  const updatedAt = c.updatedAt ?? '';
  if (c.rows.length === 0) return { status: 'empty', fields: [], rows: [], updatedAt, live };
  // O canal não traz o contrato de saída: os campos são as chaves das linhas.
  const fields = Object.keys(c.rows[c.rows.length - 1]!).map((field) => ({ field }));
  return { status: 'ready', fields, rows: c.rows, updatedAt, live };
}

/** De onde vêm os dados: a publicação exibida ou o rascunho em edição (pré-visualização do editor). */
export type DataSource = { releaseId: string; dashboardId?: undefined } | { dashboardId: string; releaseId?: undefined };

interface PainelEmGradeProps {
  doc: Dashboard;
  source: DataSource;
  /** Número da publicação, para o selo; sem ele (pré-visualização), sem selo. */
  releaseNumber?: number;
  hostVariables: VariableValues | undefined;
  onEvent: DashboardViewerProps['onEvent'];
  /** Navegação pedida pelo blueprint; quem navega é o hospedeiro. */
  onNavigate?: DashboardViewerProps['onNavigate'];
  /** Console de depuração do blueprint (pré-visualização do editor, add-blueprint 4.3). */
  onBlueprintLog?: (entry: MotorLog) => void;
  /** Mostra "Exportar PNG" na barra (visualizador, com `export.image.enabled` ligado). */
  exportable?: boolean;
  /**
   * Exibição de telão (ADR-024): ocupa a janela, sem barra de filtros, com o cursor sumindo quando parado e
   * um botão de tela cheia que aparece com o cursor.
   */
  exibicao?: boolean;
  /**
   * Página de desenho do envio agendado (ADR-031, item 5): sem barra de filtros nem botões, na altura natural do
   * painel, para a captura da página inteira.
   */
  desenho?: boolean;
  /**
   * Parâmetros do visualizador já lidos por quem monta o painel (`null` enquanto chegam). Sem a propriedade, o
   * blueprint busca os dele, e só se o painel tiver nós.
   */
  viewerSettings?: EditorSettings | null;
}

export function PainelEmGrade({ doc, source, releaseNumber, hostVariables, onEvent, onNavigate, onBlueprintLog, exportable = false, exibicao = false, desenho = false, viewerSettings }: PainelEmGradeProps) {
  const exportRef = useRef<HTMLDivElement>(null);
  const canvas = doc.layout?.mode === 'canvas';
  const telaCheia = useTelaCheia(exportRef);
  const cursorOculto = useCursorOculto(telaCheia.ativa || exibicao);
  // Na exibição e em tela cheia, só o painel, ocupando a área toda.
  const ocupaTudo = telaCheia.ativa || exibicao;
  // Fundo do painel: cor ou gradiente (RFC-003, seção 6).
  const fundo = fundoCss(doc.theme?.background);
  const { api, i18n, hostScheme, palettes, widgets: registry } = useArchBoard();
  const mantine = useMantineTheme();
  const host = useStable(hostVariables);

  // Variáveis desta instância (spec viewer, "Origem e precedência das variáveis"): escolha do usuário,
  // hospedeiro, URL e padrão do painel. As escolhas do usuário ficam só aqui.
  const [control, setControl] = useState<Record<string, unknown>>({});
  const [search, setSearch] = useState(() => (typeof location === 'undefined' ? '' : location.search));
  useEffect(() => {
    const onPop = () => setSearch(location.search);
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, []);
  const url = useMemo(() => urlValues(doc.variables, search), [doc.variables, search]);
  // Os presets ("thisMonth") são calculados no dia de hoje; quando o dia vira, os períodos mudam.
  const [today, setToday] = useState(() => isoDate(new Date()));
  const winning = useMemo(() => winningValues(doc.variables, { control, host, url }, dateOf(today)), [doc.variables, control, host, url, today]);
  const values = useMemo(() => Object.fromEntries(Object.entries(winning).map(([k, w]) => [k, w.value])), [winning]);
  const raw = useMemo(() => Object.fromEntries(Object.entries(winning).map(([k, w]) => [k, w.raw])), [winning]);
  const setVariable = useCallback((key: string, value: unknown) => setControl((v) => ({ ...v, [key]: value })), []);
  // Filtro cruzado: o evento do widget passa pelas `interactions` dele antes de ir ao hospedeiro.
  const widgetById = useMemo(() => new Map((doc.widgets ?? []).map((w) => [w.id, w])), [doc.widgets]);
  const variableByKey = useMemo(() => new Map((doc.variables ?? []).map((v) => [v.key, v])), [doc.variables]);
  const handleEvent = useCallback((widgetId: string, event: string, payload?: unknown) => {
    const w = widgetById.get(widgetId);
    // Controle ligado a variável (RFC-003, seção 4.1): `change` grava a variável como escolha do usuário;
    // valor ausente limpa a escolha.
    const bound = typeof w?.props?.variable === 'string' ? w.props.variable : undefined;
    if (event === 'change' && bound && registry.get(w!.type)?.category === 'control') {
      const v = variableByKey.get(bound);
      const value = v?.type === 'number' && typeof payload === 'string' ? Number(payload) : payload;
      setControl((c) => {
        const next = { ...c };
        if (value === undefined || value === null) delete next[bound]; else next[bound] = value;
        return next;
      });
    } else {
      setControl((c) => applyInteraction(w, event, payload, c));
    }
    // Blueprint (add-blueprint, 4.1): o evento também entra no grafo, depois do filtro cruzado.
    motorRef.current?.widgetEvent(widgetId, event, payload);
    onEvent?.(widgetId, event, payload);
  }, [widgetById, variableByKey, registry, onEvent]);
  const variablesCtx = useMemo(() => ({ values, setVariable }), [values, setVariable]);

  // Controles recebem o valor atual e as opções da variável ligada (o `button` mantém o próprio `value`).
  const baseWidgets = useMemo(() => (doc.layout?.mode === 'canvas' ? canvasWidgets : gridWidgets)(doc.widgets ?? []), [doc.widgets, doc.layout?.mode]);
  const widgets = useMemo(() => baseWidgets.map((w) => {
    const key = typeof w.props?.variable === 'string' ? w.props.variable : undefined;
    const v = key ? variableByKey.get(key) : undefined;
    if (!key || !v || registry.get(w.type)?.category !== 'control') return w;
    const extra: Record<string, unknown> = { options: optionsOf(v) ?? [] };
    if (w.props?.label === undefined && typeof v.label === 'string') extra.label = v.label;
    if (w.type !== 'button') extra.value = w.type === 'date-range' ? raw[key] : values[key];
    return { ...w, props: { ...w.props, ...extra } };
  }), [baseWidgets, variableByKey, registry, values, raw]);
  // Tarefas 4.1 e 4.2: trocar o esquema do hospedeiro refaz só o tema; os dados ficam no agendador.
  const theme = useMemo(() => resolveTheme(doc.theme, hostScheme, mantine, palettes), [doc.theme, hostScheme, mantine, palettes]);
  // Tema por widget só muda com o tema do painel ou o estilo: o gráfico não é recriado a cada render.
  const themeById = useMemo(() => new Map(baseWidgets.map((w) => [w.id, widgetTheme(theme, w.style)])), [baseWidgets, theme]);

  // Datasets de tempo real (ADR-011): descobertos pela recusa de /data com dataset.stream.wrong-type (RFC-002,
  // seção 8); a partir daí, vêm do canal, e não de /data.
  const [streams, setStreams] = useState<ReadonlySet<string>>(() => new Set());

  // Tarefa 3.3: uma chamada por (dataset, parâmetros), com o resultado entregue a todos os widgets.
  const calls = useMemo(() => planCalls(widgets.filter((w) => w.data?.dataset && !streams.has(w.data.dataset)).map((w) => ({
    widgetId: w.id, dataset: w.data!.dataset, params: resolveParams(w.data!.params, values),
  }))), [widgets, values, streams]);
  const keyByWidget = useMemo(() => {
    const m = new Map<string, string>();
    for (const c of calls) for (const id of c.widgetIds) m.set(id, c.key);
    return m;
  }, [calls]);

  const sourceRef = useRef(source);
  sourceRef.current = source;
  const [scheduler] = useState(() => new DataScheduler((call: DataCall, signal) =>
    api.queryData({ ...sourceRef.current, widgetId: call.widgetIds[0]!, dataset: call.dataset, params: call.params }, { signal })
      .catch((e: unknown) => {
        if ((e as { code?: string } | null)?.code === STREAM_WRONG_TYPE) {
          setStreams((s) => (s.has(call.dataset) ? s : new Set([...s, call.dataset])));
        }
        throw e;
      })));
  useSyncExternalStore(scheduler.subscribe, scheduler.getVersion);
  useEffect(() => scheduler.sync(calls), [scheduler, calls]);
  useEffect(() => () => scheduler.reset(), [scheduler]);

  // Um canal por dataset de tempo real, compartilhado pelos widgets (ADR-011, adendo).
  const [channels] = useState(() => new StreamChannels((dataset, widgetId, onEvent, opts) => {
    const s = sourceRef.current;
    const target = s.releaseId !== undefined ? { dataset, widgetId, releaseId: s.releaseId } : { dataset, widgetId, dashboardId: s.dashboardId! };
    return api.openStream(target, onEvent, opts);
  }));
  useSyncExternalStore(channels.subscribe, channels.getVersion);
  const streamEntries = useMemo(() => [...streams].map((dataset) => ({
    dataset, widgetId: widgets.find((w) => w.data?.dataset === dataset)?.id ?? '',
  })).filter((e) => e.widgetId), [streams, widgets]);
  useEffect(() => channels.sync(streamEntries), [channels, streamEntries]);
  useEffect(() => () => channels.reset(), [channels]);

  // Blueprint (add-blueprint, 4.1 a 4.6): um motor por painel, com os parâmetros do tenant.
  // Widgets ocultos por `visibility`: o espaço fica na grade (RFC-004, seção 1.3).
  const [hidden, setHidden] = useState<ReadonlySet<string>>(() => new Set());
  // Popups abertos, um por nó `popup`, na ordem de abertura.
  const [popups, setPopups] = useState<readonly PopupRequest[]>([]);
  const popupsRef = useRef(popups);
  popupsRef.current = popups;
  const closePopup = useCallback((nodeId: string) => {
    if (!popupsRef.current.some((p) => p.nodeId === nodeId)) return;
    popupsRef.current = popupsRef.current.filter((p) => p.nodeId !== nodeId);
    setPopups(popupsRef.current);
    // `closed` é um disparo novo, depois do que fechou o popup.
    queueMicrotask(() => motorRef.current?.popupClosed(nodeId));
  }, []);
  const motorRef = useBlueprintMotor(doc, {
    values, setVariable,
    reload: (widgetId) => { const key = keyByWidget.get(widgetId); if (key) scheduler.retry(key); },
    visibility: (ids, mode) => setHidden((h) => {
      const next = new Set(h);
      for (const id of ids) {
        const hide = mode === 'hide' || (mode === 'toggle' && !h.has(id));
        if (hide) next.add(id); else next.delete(id);
      }
      return next;
    }),
    openPopup: (request) => {
      popupsRef.current = [...popupsRef.current.filter((p) => p.nodeId !== request.nodeId), request];
      setPopups(popupsRef.current);
    },
    closePopup,
    navigate: (request) => onNavigate?.(request),
    log: onBlueprintLog,
  }, viewerSettings);
  // Nó `stream` (4.6): as mensagens do mesmo canal dos widgets, sem abrir outro.
  const widgetsRef = useRef(widgets);
  widgetsRef.current = widgets;
  useEffect(() => channels.onMessage((dataset, rows) => {
    for (const w of widgetsRef.current) {
      if (w.data?.dataset !== dataset) continue;
      for (const row of rows) motorRef.current?.streamMessage(w.id, row);
    }
  }), [channels, motorRef]);

  // Tarefa 3.4.
  const interval = doc.refresh?.intervalSeconds;
  useAutoRefresh(interval, () => {
    const now = isoDate(new Date());
    // Dia novo: os períodos mudam, as chaves das chamadas também, e o sync busca o que mudou.
    if (now !== today) setToday(now);
    scheduler.refresh();
  });

  const dataFor = (w: DashboardWidget): WidgetData => {
    const dataset = w.data?.dataset;
    if (dataset && streams.has(dataset)) {
      // Só widget que aceita tempo real recebe os dados do canal (RFC-003, seção 3).
      if (!registry.get(w.type)?.acceptsStream) {
        return { status: 'error', error: { code: 'widget.stream-unsupported', message: i18n.t('widget.stream-unsupported') } };
      }
      return channelData(channels.get(dataset), i18n.t);
    }
    const key = keyByWidget.get(w.id);
    return key ? toWidgetData(scheduler.get(key), i18n.t) : NO_DATA;
  };

  // Widgets de estrutura (ADR-022): os de cima ficam na grade do painel; os filhos, na grade do pai. Grupo
  // `popupOnly` não entra no layout: só abre por um nó `popup`.
  const topLevel = widgets.filter((w) => !w.parent && w.popupOnly !== true);
  const cell = (w: DashboardWidget) => {
    const key = keyByWidget.get(w.id);
    const oculto = hidden.has(w.id);
    return (
      <div style={{ ...cardStyle(theme, w.style, semMoldura(w.type)), ...(oculto ? { visibility: 'hidden' } : {}) }} data-cell={w.id}
        data-hidden={oculto || undefined} aria-hidden={oculto || undefined}>
        <WidgetIdProvider value={w.id}>
          <WidgetFrame widget={w} data={dataFor(w)} theme={themeById.get(w.id) ?? theme} mode="view"
            onRetry={key ? () => scheduler.retry(key) : undefined} onEvent={handleEvent} />
        </WidgetIdProvider>
      </div>
    );
  };
  const structure = {
    renderChildren: (parentId: string, slot?: string) => {
      const children = widgets.filter((w) => w.parent?.id === parentId && (slot === undefined ? !w.parent.slot : w.parent.slot === slot));
      if (children.length === 0) return null;
      const testId = `children-${parentId}${slot ? `-${slot}` : ''}`;
      // No canvas, filhos em pixels relativos ao pai (ADR-022, item 7); na grade, grade interna.
      return canvas ? <CanvasInterno items={children} renderItem={cell} testId={testId} />
        : <GradeInterna layout={doc.layout} items={children} renderItem={cell} testId={testId} />;
    },
  };

  return (
    <VariablesContext.Provider value={variablesCtx}>
      {/* Esquema do painel em todo o conteúdo: um painel escuro fica escuro mesmo em hospedeiro claro. */}
      <div ref={exportRef} data-scheme={theme.scheme} data-fullscreen={telaCheia.ativa || undefined}
        style={{ background: fundo ?? theme.tokens.body, color: theme.tokens.text, fontFamily: theme.tokens.fontFamily,
          cursor: cursorOculto ? 'none' : undefined, ...(ocupaTudo ? { width: '100vw', height: '100vh' } : {}),
          ...(exibicao ? { position: 'relative', overflow: canvas ? 'hidden' : 'auto' } : {}) }}>
      {/* Em tela cheia (TV, modo quiosque), só o painel: a barra some, e os filtros continuam com os valores escolhidos. */}
      {exibicao && !cursorOculto && !telaCheia.ativa && telaCheia.disponivel && (
        <Button size="xs" variant="default" data-testid="display-fullscreen" onClick={() => { void telaCheia.alternar(); }}
          style={{ position: 'absolute', top: 8, right: 8, zIndex: 10 }}>
          {i18n.t('visualizador.tela-cheia')}
        </Button>
      )}
      {!exibicao && !desenho && (
      <Group data-testid="viewer-filters" gap="xs" p="xs" align="flex-end" style={telaCheia.ativa ? { display: 'none' } : undefined}>
        <BarraDeFiltros doc={doc} values={values} raw={raw} setVariable={setVariable} today={dateOf(today)} />
        {releaseNumber !== undefined && (
          <Badge variant="light" styles={{ root: { background: theme.tokens.hover, color: theme.tokens.positive } }}>{i18n.t('visualizador.publicado', { number: releaseNumber })}</Badge>
        )}
        {interval ? <Badge variant="default">{refreshLabel(interval, i18n.t)}</Badge> : null}
        {exportable && <BotaoExportar target={exportRef} name={doc.name} background={theme.tokens.body} />}
        {canvas && telaCheia.disponivel && (
          <Button size="xs" variant="default" data-testid="viewer-fullscreen" data-export-ignore="" onClick={() => { void telaCheia.alternar(); }}>
            {telaCheia.ativa ? i18n.t('visualizador.sair-tela-cheia') : i18n.t('visualizador.tela-cheia')}
          </Button>
        )}
      </Group>
      )}
      <StructureProvider value={structure}>
        {canvas
          ? <TelaFixa layout={doc.layout} items={topLevel} renderItem={cell} background={fundo ?? theme.tokens.body} preencherAltura={ocupaTudo}
              testId={exibicao ? 'display-stage' : desenho ? 'snapshot-stage' : 'viewer-grid'} />
          : <Grade layout={doc.layout} items={topLevel} renderItem={cell} testId={exibicao ? 'display-stage' : desenho ? 'snapshot-stage' : 'viewer-grid'} />}
        {popups.map((p) => {
          const group = p.kind === 'group' ? widgetById.get(p.widgetId) : undefined;
          if (p.kind === 'group' && !group) return null;
          const title = typeof group?.props?.title === 'string' ? group.props.title : i18n.t('visualizador.popup');
          return (
            <Modal key={p.nodeId} opened onClose={() => closePopup(p.nodeId)} title={title} size="xl" centered
              closeButtonProps={{ 'aria-label': i18n.t('visualizador.fechar-popup') }} data-testid={`popup-${p.nodeId}`}>
              {p.kind === 'group'
                ? <div style={{ minHeight: 120 }}>{cell(widgets.find((w) => w.id === p.widgetId) ?? group!)}</div>
                : <DashboardViewer slot={p.slot} variables={p.variables} onNavigate={onNavigate} />}
            </Modal>
          );
        })}
      </StructureProvider>
      </div>
    </VariablesContext.Provider>
  );
}
