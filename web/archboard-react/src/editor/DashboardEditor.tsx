// Editor de painel em grade (pacote add-grid-designer; tarefas 1.2 a 1.4). Casca com as cinco áreas do
// protótipo (data-screen "designer-grid"): cabeçalho, painel esquerdo, grade, painel direito e rodapé.
// Todo estado é desta instância: o store nasce ao montar e some ao desmontar.
import { useCallback, useEffect, useMemo, useRef, useState, useSyncExternalStore, type CSSProperties, type ReactNode } from 'react';
import { Badge, Button, Center, Group, Kbd, Loader, Menu, SegmentedControl, Select, Stack, Table, Tabs, Text, TextInput, Tooltip, useMantineTheme } from '@mantine/core';
import { Dialogo } from '../telas/Dialogo';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import type { DashboardDraft, EditorSettings } from '../api/tipos';
import type { ThemeTokens, WidgetData } from '../contrato/widget';
import { resolveText } from '../contrato/texto';
import type { Dashboard, DashboardWidget } from '../modelo';
import { resolveTheme } from '../tema/resolver';
import { themeTokens } from '../tema/tokens';
import { WidgetFrame } from '../widget/WidgetFrame';
import { DataScheduler, planCalls, type CallEntry, type DataCall } from '../visualizador/agendador';
import { gridWidgets } from '../visualizador/grade';
import { resolveParams, winningValues, type VariableValues } from '../visualizador/variaveis';
import { cardStyle, semMoldura, widgetTheme } from '../visualizador/estilo';
import { StructureProvider, WidgetIdProvider } from '../visualizador/estrutura';
import { PainelEmGrade, useStable } from '../visualizador/DashboardViewer';
import { createEditorStore, type EditorBreakpoint, type EditorState, type EditorStore } from './store';
import { addWidget, insertWidgets, moveToParent, removeWidgets, renameDashboard, resetBreakpoint, setPlacements, setTheme, withDescendants } from './comandos';
import { CLIPBOARD_TYPE, cloneForInsert, collect, parseClipboard } from './copia';
import { Biblioteca, type DragSource } from './Biblioteca';
import { Camadas } from './Camadas';
import { Datasets } from './Datasets';
import { Variaveis } from './Variaveis';
import { PainelDoWidget, type AbaDoWidget } from './PainelDoWidget';
import { PainelDoPainel } from './PainelDoPainel';
import { Filtros } from './Filtros';
import { AcaoIcone, BotaoIcone } from '../icones/BotaoIcone';
import { AbaComIcone } from '../icones/editor';
import { DEFAULT_ICONS } from '../icones/nomes';
import { BotaoExportar } from '../exportar/BotaoExportar';
import { useStrongColor } from './cores';
import { Historico } from './Historico';
import { SalvarComoTemplate } from './SalvarComoTemplate';
import { Publicacao } from './Publicacao';
import { AbaDados } from './AbaDados';
import { useDatasets } from './useDatasets';
import { GradeDoEditor, GradeInternaDoEditor } from './GradeDoEditor';
import { enabledTypes, newWidget, nextWidgetId } from './novoWidget';
import type { AnyWidgetDefinition } from '../registro/registro';
import { ensureSaved, parseDuration, useAutosave, type SaveStatus } from './salvamento';
import { PalcoDoEditor } from './canvas/PalcoDoEditor';
import { Organizar } from './canvas/Organizar';
import { PosicaoNoCanvas } from './canvas/PosicaoNoCanvas';
import { newCanvasWidget } from './canvas/comandos';
import { CanvasInterno, canvasWidgets, fundoCss } from '../visualizador/canvas';
import { SHORTCUTS, keysLabel, useShortcuts, type ShortcutName } from './atalhos';
import { EditorDeBlueprint } from './blueprint/EditorDeBlueprint';
import { GavetaDoAssistente, type DraftShown } from '../assistente/GavetaDoAssistente';
import { draftLayer } from '../assistente/patch';
import { appendLog, ConsoleDeDepuracao } from './blueprint/ConsoleDeDepuracao';
import type { MotorLog } from '../blueprint/motor';
import type { NodeContext } from '../blueprint/grafo';
import { LIMITES_PADRAO, type Limites } from '../blueprint/expressoes';

export interface DashboardEditorProps {
  dashboardId: string;
  /**
   * Sair do editor. Só é chamado com o rascunho gravado ou depois de o autor confirmar que sai sem salvar. Sem a
   * propriedade, não há botão de sair.
   */
  onExit?: () => void;
  /**
   * Endereço do telão para um link de exibição recém-criado (ADR-024): a rota pública do hospedeiro com o
   * `DashboardDisplay`, com o token no fragmento, por exemplo `` (t) => `${origin}/telao#t=${t}` ``. Sem a
   * propriedade, o editor mostra só o fragmento `#t=<token>`.
   */
  displayUrl?: (token: string) => string;
  /**
   * Valores de variáveis do hospedeiro, os mesmos que ele passa ao `DashboardViewer`: valem nos dados da edição e
   * da pré-visualização, acima do padrão do painel, e não são gravados no rascunho.
   */
  variables?: VariableValues;
}

/** Espera do salvamento automático quando o parâmetro do tenant não chega (RFC-005: `editor.autosave`). */
const DEFAULT_AUTOSAVE_MS = 5000;
/** Largura da área de edição por breakpoint; `lg` ocupa o espaço disponível. */
const BOARD_WIDTH: Record<EditorBreakpoint, number | undefined> = { lg: undefined, md: 996, sm: 768, xs: 480 };
const BOARD_PADDING = 4;

type Load = { status: 'loading' } | { status: 'error'; error: unknown } | { status: 'ready'; draft: DashboardDraft; settings: EditorSettings };

export function DashboardEditor({ dashboardId, onExit, displayUrl, variables }: DashboardEditorProps) {
  const { api, i18n } = useArchBoard();
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoad({ status: 'loading' });
    Promise.all([api.getDashboard(dashboardId, { signal: controller.signal }), api.getEditorSettings({ signal: controller.signal })]).then(
      ([draft, settings]) => { if (!controller.signal.aborted) setLoad({ status: 'ready', draft, settings }); },
      (error) => { if (!controller.signal.aborted) setLoad({ status: 'error', error }); },
    );
    return () => controller.abort();
  }, [api, dashboardId, attempt]);

  if (load.status === 'loading') {
    return <div data-screen="designer-grid" data-state="loading"><Center p="xl"><Loader aria-label={i18n.t('editor.carregando')} /></Center></div>;
  }
  if (load.status === 'error') {
    return (
      <div data-screen="designer-grid" data-state="error">
        <Center p="xl">
          <Stack align="center" gap="xs" role="alert">
            <Text fw={500}>{i18n.t('editor.erro-ao-carregar')}</Text>
            <Text size="sm">{problemMessage(load.error, i18n.t)}</Text>
            <Button size="xs" variant="light" onClick={() => setAttempt((n) => n + 1)}>{i18n.t('widget.tentar-de-novo')}</Button>
          </Stack>
        </Center>
      </div>
    );
  }
  return <Editor key={load.draft.id} draft={load.draft} settings={load.settings} onExit={onExit} displayUrl={displayUrl} variables={variables} />;
}

function useEditorState<T>(store: EditorStore, pick: (s: EditorState) => T): T {
  return pick(useSyncExternalStore(store.subscribe, store.getState));
}

const NO_DATA: WidgetData = { status: 'none' };

function toWidgetData(entry: CallEntry | undefined, t: (k: string, p?: Record<string, string | number>) => string): WidgetData {
  if (!entry || entry.status === 'loading') return { status: 'loading' };
  if (entry.status === 'error') {
    return { status: 'error', error: { code: (entry.error as { code?: string })?.code ?? 'client.unknown', message: problemMessage(entry.error, t) }, updatedAt: entry.updatedAt };
  }
  const r = entry.response;
  return r.rows.length === 0 ? { status: 'empty', fields: r.fields, rows: [], updatedAt: entry.updatedAt }
    : { status: 'ready', fields: r.fields, rows: r.rows, updatedAt: entry.updatedAt, truncated: r.meta?.truncated };
}

interface EditorProps { draft: DashboardDraft; settings: EditorSettings; onExit?: () => void; displayUrl?: (token: string) => string; variables?: VariableValues }

function Editor({ draft, settings, onExit, displayUrl, variables }: EditorProps) {
  const { api, i18n, hostScheme, palettes, widgets: registry } = useArchBoard();
  const mantine = useMantineTheme();
  const undoSteps = typeof settings['editor.undo-steps'] === 'number' ? settings['editor.undo-steps'] : undefined;
  const [store] = useState(() => createEditorStore(draft.document, { undoSteps }));
  const state = useEditorState(store, (s) => s);
  const { doc, selection, breakpoint } = state;

  // Salvamento: revisão lida e gravada guardada fora do store (não é alteração do documento).
  const revision = useRef(draft.revision);
  const save = useCallback(async (d: Dashboard) => {
    const saved = await api.saveDashboard(draft.id, d, revision.current);
    revision.current = saved.revision;
  }, [api, draft.id]);
  const delayMs = parseDuration(settings['editor.autosave'], DEFAULT_AUTOSAVE_MS);
  const { status, saveNow, resolved, saveBeforeExit, discard } = useAutosave({ store, save, delayMs });
  const reload = useCallback(async () => {
    const current = await api.getDashboard(draft.id);
    revision.current = current.revision;
    store.reset(current.document);
    resolved();
  }, [api, draft.id, store, resolved]);

  const [help, setHelp] = useState(false);
  const [filtros, setFiltros] = useState(false);
  const [historico, setHistorico] = useState(false);
  const [comoTemplate, setComoTemplate] = useState(false);
  // "Sair" não gravou: pergunta antes de fechar.
  const [sairSemSalvar, setSairSemSalvar] = useState(false);
  // Aba do painel direito: a mesma ao trocar de widget selecionado.
  const [abaDireita, setAbaDireita] = useState<AbaDoWidget>('style');
  const exportRef = useRef<HTMLDivElement>(null);
  const [publicar, setPublicar] = useState(false);
  const [activeReleaseId, setActiveReleaseId] = useState(draft.activeReleaseId);
  const saved = useCallback(() => ensureSaved(store, saveNow), [store, saveNow]);
  // Restaurar troca o rascunho no servidor: o editor recomeça dele, com a revisão nova.
  const restored = useCallback((d: DashboardDraft) => {
    revision.current = d.revision;
    store.reset(d.document);
  }, [store]);
  const [preview, setPreview] = useState(false);
  // Assistente de IA (add-design-assistant, grupo 4): a gaveta e o rascunho pendente, mostrado por cima do painel.
  const [assistente, setAssistente] = useState(false);
  const [rascunho, setRascunho] = useState<DraftShown | null>(null);
  // Console de depuração do blueprint na pré-visualização (add-blueprint, 4.3): começa vazio a cada entrada.
  const [motorLog, setMotorLog] = useState<readonly MotorLog[]>([]);
  const onBlueprintLog = useCallback((entry: MotorLog) => setMotorLog((l) => appendLog(l, entry)), []);
  // Blueprint (add-blueprint, 3.2): as colunas do meio dão lugar ao editor do grafo.
  const [blueprint, setBlueprint] = useState(false);
  const blueprintContext = useMemo<NodeContext>(() => {
    const list = (v: unknown) => (Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : []);
    return {
      minRefreshSeconds: parseDuration(settings['data.min-refresh'], 30_000) / 1000,
      routes: list(settings['blueprint.navigate-routes']),
      slots: list(settings['publish.slots']),
    };
  }, [settings]);
  // Limites das expressões do tenant; sem o parâmetro, o padrão do catálogo (RFC-005).
  const blueprintLimits = useMemo<Limites>(() => {
    const n = (k: string, d: number) => (typeof settings[k] === 'number' ? settings[k] as number : d);
    return {
      profundidade: n('blueprint.max-expression-depth', LIMITES_PADRAO.profundidade),
      operacoes: n('blueprint.max-expression-ops', LIMITES_PADRAO.operacoes),
      lista: n('blueprint.max-list-size', LIMITES_PADRAO.lista),
    };
  }, [settings]);
  // Seleção (tarefa 3.3): excluir, duplicar, copiar e colar; a área de transferência leva os widgets
  // em JSON, com os filhos das estruturas, e uma cópia fica aqui para colar no mesmo editor.
  const clipboard = useRef<string | null>(null);
  const removeSelected = useCallback(() => {
    const ids = store.getState().selection;
    if (ids.length > 0) store.execute(removeWidgets(ids));
  }, [store]);
  const insertCopies = useCallback((source: Dashboard['widgets'], label: string) => {
    if (!source || source.length === 0) return;
    const copies = cloneForInsert(store.getState().doc, source);
    store.execute(insertWidgets(copies, label));
    const roots = copies.filter((c) => !c.parent || !copies.some((x) => x.id === c.parent!.id));
    store.select(roots.map((c) => c.id));
  }, [store]);
  const duplicate = useCallback(() => {
    const { doc: d, selection: sel } = store.getState();
    insertCopies(collect(d, sel), 'editor.comando.duplicar');
  }, [store, insertCopies]);
  const copyText = useCallback(() => {
    const { doc: d, selection: sel } = store.getState();
    if (sel.length === 0) return null;
    const text = JSON.stringify({ archboard: 'widgets', widgets: collect(d, sel) });
    clipboard.current = text;
    return text;
  }, [store]);
  useEffect(() => {
    const editing = (t: EventTarget | null) => !!(t as HTMLElement | null)?.closest?.('input, textarea, [contenteditable="true"]');
    const onCopy = (e: ClipboardEvent) => {
      if (editing(e.target)) return;
      const text = copyText();
      if (!text || !e.clipboardData) return;
      e.clipboardData.setData(CLIPBOARD_TYPE, text);
      e.clipboardData.setData('text/plain', text);
      e.preventDefault();
    };
    const onPaste = (e: ClipboardEvent) => {
      if (editing(e.target)) return;
      const source = parseClipboard(e.clipboardData?.getData(CLIPBOARD_TYPE) || e.clipboardData?.getData('text/plain')) ?? parseClipboard(clipboard.current);
      if (!source) return;
      e.preventDefault();
      insertCopies(source, 'editor.comando.colar');
    };
    window.addEventListener('copy', onCopy);
    window.addEventListener('paste', onPaste);
    return () => { window.removeEventListener('copy', onCopy); window.removeEventListener('paste', onPaste); };
  }, [copyText, insertCopies]);

  useShortcuts({
    undo: () => store.undo(),
    redo: () => store.redo(),
    save: () => { void saveNow(); },
    deselect: () => store.select([]),
    help: () => setHelp(true),
    remove: removeSelected,
    duplicate,
  });

  // Dados de prévia do rascunho: mesma regra de chamadas do visualizador, com os valores do
  // hospedeiro e os padrões das variáveis.
  const host = useStable(variables);
  const [today] = useState(() => new Date());
  const values = useMemo(() => Object.fromEntries(Object.entries(winningValues(doc.variables, { control: {}, host, url: {} }, today))
    .map(([k, w]) => [k, w.value])), [doc.variables, host, today]);
  // Canvas livre (add-free-canvas): os widgets em pixels; na grade, os com posição de grade.
  const canvas = doc.layout?.mode === 'canvas';
  // Camada de rascunho (4.2): o painel com o patch, travado, com a marca do que é novo, alterado ou removido.
  const camada = useMemo(() => (rascunho ? draftLayer(doc, rascunho.patch) : null), [doc, rascunho]);
  const shownWidgets = camada ? camada.doc.widgets : doc.widgets;
  const widgets = useMemo(() => (canvas ? canvasWidgets : gridWidgets)(shownWidgets ?? []), [shownWidgets, canvas]);
  const [zoom, setZoom] = useState(1);
  const calls = useMemo(() => planCalls(widgets.filter((w) => w.data?.dataset).map((w) => ({
    widgetId: w.id, dataset: w.data!.dataset, params: resolveParams(w.data!.params, values),
  }))), [widgets, values]);
  const keyByWidget = useMemo(() => {
    const m = new Map<string, string>();
    for (const c of calls) for (const id of c.widgetIds) m.set(id, c.key);
    return m;
  }, [calls]);
  const [scheduler] = useState(() => new DataScheduler((call: DataCall, signal) =>
    api.queryData({ dashboardId: draft.id, widgetId: call.widgetIds[0]!, dataset: call.dataset, params: call.params }, { signal })));
  useSyncExternalStore(scheduler.subscribe, scheduler.getVersion);
  // A chamada de dados do rascunho só aceita dataset que o rascunho gravado usa: sincroniza depois de
  // cada gravação (e na abertura, quando nada mudou).
  const inSync = state.version === state.savedVersion;
  useEffect(() => { if (inSync) scheduler.sync(calls); }, [scheduler, calls, inSync]);
  const datasets = useDatasets();
  const datasetList = datasets.status === 'ready' ? datasets.list : undefined;
  useEffect(() => () => scheduler.reset(), [scheduler]);

  const theme = useMemo(() => resolveTheme(doc.theme, hostScheme, mantine, palettes), [doc.theme, hostScheme, mantine, palettes]);
  // Moldura do editor no esquema do hospedeiro, com o texto secundário de contraste AA (tokens do pacote).
  const chrome = useMemo(() => themeTokens(mantine, hostScheme), [mantine, hostScheme]);
  const themeById = useMemo(() => new Map(widgets.map((w) => [w.id, widgetTheme(theme, w.style)])), [widgets, theme]);
  const selected = new Set(selection);

  const cell = (w: DashboardWidget) => {
    const key = keyByWidget.get(w.id);
    const data = key ? toWidgetData(scheduler.get(key), i18n.t) : NO_DATA;
    const isSel = !preview && !camada && selected.has(w.id);
    const marca = camada?.marks.get(w.id);
    const corDaMarca = marca === 'added' ? theme.tokens.positive : marca === 'removed' ? theme.tokens.negative : theme.tokens.primary;
    // No canvas, a seleção é desenhada pelo palco (com alças); na grade, pelo contorno da célula.
    const style: CSSProperties = { ...cardStyle(theme, w.style, semMoldura(w.type)), outline: isSel && !canvas ? `2px solid ${theme.tokens.primary}` : undefined, outlineOffset: -2,
      ...(marca ? { outline: `2px ${marca === 'removed' ? 'dashed' : 'solid'} ${corDaMarca}`, opacity: marca === 'removed' ? 0.5 : undefined, position: 'relative' } : {}) };
    return (
      <div style={style} data-cell={w.id} data-selected={isSel || undefined} data-draft={marca}
        // Seleciona sem interromper o clique: abas e controles dentro do widget continuam funcionando. Em
        // estruturas, a célula de dentro é a última a selecionar. Com rascunho pendente, nada se seleciona.
        onClickCapture={preview || camada ? undefined : (e) => {
          store.select(e.shiftKey || e.metaKey || e.ctrlKey ? (selected.has(w.id) ? selection.filter((x) => x !== w.id) : [...selection, w.id]) : [w.id]);
        }}>
        <WidgetIdProvider value={w.id}>
          <WidgetFrame widget={w} data={data} theme={themeById.get(w.id) ?? theme} mode={preview ? 'view' : 'edit'}
            onRetry={key ? () => scheduler.retry(key) : undefined} />
        </WidgetIdProvider>
        {marca && (
          <span style={{ position: 'absolute', top: 4, right: 4, fontSize: 11, padding: '0 6px', borderRadius: 4, background: corDaMarca, color: theme.tokens.body }}>
            {t(`assistente.marca.${marca}`)}
          </span>
        )}
      </div>
    );
  };
  const structure = {
    renderChildren: (parentId: string, slot?: string) => {
      const children = widgets.filter((w) => w.parent?.id === parentId && (slot === undefined ? !w.parent.slot : w.parent.slot === slot));
      const testId = `children-${parentId}${slot ? `-${slot}` : ''}`;
      // No canvas, filhos em pixels relativos ao pai (ADR-022, item 7).
      if (canvas) return children.length > 0 ? <CanvasInterno items={children} renderItem={cell} testId={testId} /> : null;
      // Grade interna editável: soltar da biblioteca cria o widget como filho deste slot (ADR-022).
      return <GradeInternaDoEditor {...gridProps} items={children} testId={`children-${parentId}${slot ? `-${slot}` : ''}`}
            onDropType={(type, at) => { const def = registry.get(type); if (def && allowed(type)) add(def, at, { id: parentId, slot }); }} />;
    },
  };

  const columns = typeof doc.layout?.columns === 'number' ? doc.layout.columns : 24;
  // Biblioteca: o tipo arrastado fica aqui até soltar; tipos liberados pelo tenant.
  const [drag] = useState<DragSource>(() => ({ type: null }));
  const allowed = useMemo(() => enabledTypes(settings['widgets.enabled-types']), [settings]);
  const add = (def: AnyWidgetDefinition, at?: { x: number; y: number }, parent?: { id: string; slot?: string }) => {
    const atual = store.getState().doc;
    // No canvas, o widget nasce em pixels, centrado no ponto solto (ou no meio da tela).
    const base = canvas
      ? newCanvasWidget(atual, def, nextWidgetId(atual, def.type), at && { x: at.x - def.defaultSize.canvas.w / 2, y: at.y - def.defaultSize.canvas.h / 2 })
      : newWidget(atual, def, { breakpoint, at, columns });
    const w = parent ? { ...base, parent: parent.slot ? { id: parent.id, slot: parent.slot } : { id: parent.id } } : base;
    store.execute(addWidget(w));
    store.select([w.id]);
  };
  const gridProps = {
    layout: doc.layout, breakpoint, renderItem: (w: DashboardWidget) => cell(w), drag, registry, accent: theme.tokens.primary,
    onCells: (cells: ReadonlyMap<string, { x: number; y: number; w: number; h: number }>) => store.execute(setPlacements(breakpoint, cells)),
  };
  const boardWidth = BOARD_WIDTH[breakpoint];
  const t = i18n.t;

  return (
    <div data-screen={blueprint ? 'blueprint' : canvas ? 'designer-canvas' : 'designer-grid'} data-state="ready" data-scheme={theme.scheme}
      // O cinza "dimmed" do Mantine fica abaixo do contraste AA; no editor, vale o texto secundário do pacote.
      style={{ display: 'grid', gridTemplateRows: 'auto 1fr auto', gridTemplateColumns: '242px 1fr 288px', height: '100%', minHeight: 480, minWidth: 1040,
        ['--mantine-color-dimmed' as string]: chrome.dimmed }}>
      <GavetaDoAssistente opened={assistente} onClose={() => setAssistente(false)} dashboardId={draft.id} store={store} chrome={chrome}
        enabledTypesSetting={settings['widgets.enabled-types']} onDraft={setRascunho} />
      <Cabecalho store={store} state={state} preview={preview} blueprint={blueprint}
        assistant={assistente} onAssistant={() => { setAssistente((a) => !a); setPreview(false); setBlueprint(false); }}
        onPreview={async () => {
          // O visualizador lê os dados do rascunho gravado: grava antes de entrar.
          if (!preview) await saveNow();
          setMotorLog([]);
          setPreview((p) => !p);
          setBlueprint(false);
          store.select([]);
        }}
        // Sem seleção de widget no blueprint: o atalho de excluir não pode apagar widget escondido.
        onBlueprint={() => { setBlueprint((b) => !b); setPreview(false); store.select([]); }}
        settings={settings} onExit={onExit && (async () => { if (await saveBeforeExit()) onExit(); else setSairSemSalvar(true); })} onHelp={() => setHelp(true)}
        onFilters={() => setFiltros(true)} filterCount={(doc.filters ?? []).length}
        onHistory={() => setHistorico(true)} onPublish={() => setPublicar(true)} onSaveTemplate={() => setComoTemplate(true)}
        exportButton={settings['export.image.enabled'] !== false
          ? <BotaoExportar target={exportRef} name={doc.name} background={theme.tokens.body} before={async () => {
              // Sem a moldura de seleção na imagem; espera o React redesenhar.
              store.select([]);
              await new Promise((r) => requestAnimationFrame(() => r(undefined)));
            }} />
          : null} />
      <SalvarComoTemplate opened={comoTemplate} onClose={() => setComoTemplate(false)} dashboardId={draft.id} name={doc.name}
        target={exportRef} background={theme.tokens.body} before={async () => {
          // O template parte do rascunho gravado; a miniatura, da tela sem a moldura de seleção.
          await saved();
          store.select([]);
          await new Promise((r) => requestAnimationFrame(() => r(undefined)));
        }} />
      <Historico opened={historico} onClose={() => setHistorico(false)} dashboardId={draft.id} activeReleaseId={activeReleaseId}
        chrome={chrome} saveNow={saved} onRestored={restored} onReverted={(d) => setActiveReleaseId(d.activeReleaseId)} displayUrl={displayUrl} />
      <Publicacao opened={publicar} onClose={() => setPublicar(false)} doc={doc} dashboardId={draft.id} chrome={chrome} saveNow={saved}
        datasets={datasetList} slots={blueprintContext.slots} onGoTo={(id) => { setPreview(false); store.select([id]); }}
        onPublished={(r) => setActiveReleaseId(r.id)} />
      <Filtros store={store} doc={doc} datasets={datasets} chrome={chrome} opened={filtros} onClose={() => setFiltros(false)} />

      {blueprint
        ? <EditorDeBlueprint store={store} doc={doc} chrome={chrome} scheme={theme.scheme === 'dark' ? 'dark' : 'light'} context={blueprintContext} limits={blueprintLimits} />
        : <>
      <aside data-testid="left-panel" style={{ borderRight: '1px solid var(--mantine-color-default-border)', overflow: 'auto', minHeight: 0 }}>
        <Tabs defaultValue="lib">
          <Tabs.List grow>
            <Tabs.Tab value="lib" px={2}><AbaComIcone icone="componentsTab" rotulo={t('editor.esquerdo.componentes')} /></Tabs.Tab>
            <Tabs.Tab value="layers" px={2}><AbaComIcone icone="layersTab" rotulo={t('editor.esquerdo.camadas')} /></Tabs.Tab>
            <Tabs.Tab value="datasets" px={2}><AbaComIcone icone="datasetsTab" rotulo={t('editor.esquerdo.datasets')} /></Tabs.Tab>
            <Tabs.Tab value="vars" px={2}><AbaComIcone icone="variablesTab" rotulo={t('editor.esquerdo.variaveis')} /></Tabs.Tab>
          </Tabs.List>
          <Tabs.Panel value="lib" p="xs"><Biblioteca allowed={allowed} drag={drag} onAdd={(def) => add(def)} chrome={chrome} /></Tabs.Panel>
          <Tabs.Panel value="layers" p="xs"><Camadas store={store} doc={doc} selection={selection} chrome={chrome} /></Tabs.Panel>
          <Tabs.Panel value="datasets" p="xs"><Datasets chrome={chrome} state={datasets} /></Tabs.Panel>
          <Tabs.Panel value="vars" p="xs"><Variaveis store={store} doc={doc} chrome={chrome} /></Tabs.Panel>
        </Tabs>
      </aside>

      <div data-testid="canvas-grid" onClick={(e) => { if (!preview && !canvas && !(e.target as HTMLElement).closest('[data-cell]')) store.select([]); }}
        style={{ overflow: canvas && !preview ? 'hidden' : 'auto', minHeight: 0, padding: canvas && !preview ? 0 : 16, background: 'var(--mantine-color-default-hover)' }}>
        {/* A grade de dentro fica com a largura exata do breakpoint: soma-se o espaçamento e a borda da prancha. */}
        <div ref={exportRef} style={canvas && !preview
          // No canvas, o palco ocupa a área inteira: réguas, zoom e panorâmica são dele.
          ? { height: '100%', color: theme.tokens.text }
          : { margin: '0 auto', width: boardWidth && !canvas ? boardWidth + 2 * BOARD_PADDING + 2 : '100%', boxSizing: 'border-box',
            background: theme.tokens.body, color: theme.tokens.text, borderRadius: 8,
            border: '1px solid var(--mantine-color-default-border)', padding: BOARD_PADDING, minHeight: 200 }}>
          {/* Pré-visualizar: o próprio visualizador sobre o rascunho gravado, com barra de filtros, controles e
              filtro cruzado funcionando (spec designer, "Filtro cruzado sem blueprint"). */}
          {preview
            ? (
              <div data-testid="editor-preview">
                <PainelEmGrade doc={doc} source={{ dashboardId: draft.id }} hostVariables={host} onEvent={undefined} onBlueprintLog={onBlueprintLog} />
                {(doc.blueprint?.nodes?.length ?? 0) > 0 && <ConsoleDeDepuracao lines={motorLog} onClear={() => setMotorLog([])} />}
              </div>
            )
            : canvas
              ? <StructureProvider value={structure}>
                  <PalcoDoEditor doc={doc} store={store} selection={selection} renderItem={cell} accent={theme.tokens.primary}
                    snap={typeof settings['layout.canvas.snap'] === 'number' ? settings['layout.canvas.snap'] : 8}
                    background={fundoCss(doc.theme?.background) ?? theme.tokens.body} drag={drag} zoom={zoom} onZoom={setZoom}
                    novoGrupoId={() => nextWidgetId(store.getState().doc, 'group')}
                    onDropType={(type, at) => { const def = registry.get(type); if (def && allowed(type)) add(def, at); }} />
                </StructureProvider>
              : <StructureProvider value={structure}>
                <GradeDoEditor {...gridProps} items={widgets.filter((w) => !w.parent)}
                  onDropType={(type, at) => { const def = registry.get(type); if (def && allowed(type)) add(def, at); }} />
              </StructureProvider>}
        </div>
      </div>

      <aside data-testid={canvas ? 'canvas-props' : 'right-panel'} style={{ borderLeft: '1px solid var(--mantine-color-default-border)', overflow: 'auto', minHeight: 0 }}>
        {(() => {
          const acoes = (
            <Stack gap={6}>
              <Group gap={4}>
                <Button size="compact-xs" variant="default" onClick={duplicate}>{t('editor.acao.duplicar')}</Button>
                <Button size="compact-xs" variant="default" onClick={() => { const text = copyText(); if (text) void navigator.clipboard?.writeText(text).catch(() => {}); }}>
                  {t('editor.acao.copiar')}
                </Button>
                <Button size="compact-xs" variant="default" color="red" onClick={removeSelected}>{t('editor.acao.excluir')}</Button>
              </Group>
              {selection.length === 1 && !canvas && <PosicaoDoWidget store={store} doc={doc} id={selection[0]!} />}
              {selection.length === 1 && canvas && (() => {
                const w = (doc.widgets ?? []).find((x) => x.id === selection[0]);
                return w ? <PosicaoNoCanvas store={store} widget={w} /> : null;
              })()}
              {canvas && <Organizar store={store} doc={doc} selection={selection} novoGrupoId={() => nextWidgetId(store.getState().doc, 'group')} />}
            </Stack>
          );
          const one = selection.length === 1 ? (doc.widgets ?? []).find((w) => w.id === selection[0]) : undefined;
          if (one) {
            return <PainelDoWidget key={one.id} store={store} doc={doc} widget={one} chrome={chrome} acoes={acoes} aba={abaDireita} onAba={setAbaDireita}
              dados={<AbaDados store={store} doc={doc} widget={one} datasets={datasets} chrome={chrome} dashboardId={draft.id}
                saveNow={async () => { await saveNow(); }} />} />;
          }
          return (
            <Stack p="xs" gap="xs">
              {selection.length === 0
                ? <PainelDoPainel store={store} doc={doc} settings={settings} chrome={chrome} />
                : <><Text size="sm" fw={600}>{t('editor.direito.varios', { n: selection.length })}</Text>{acoes}</>}
            </Stack>
          );
        })()}
      </aside>
        </>}

      <Rodape chrome={chrome} columns={columns} breakpoint={breakpoint} count={(doc.widgets ?? []).length} status={status}
        canvas={canvas ? { w: doc.layout.width ?? 1920, h: doc.layout.height ?? 1080, zoom, snap: typeof settings['layout.canvas.snap'] === 'number' ? settings['layout.canvas.snap'] : 8, onZoom: setZoom } : undefined}
        onRetry={() => { void saveNow(); }} onReload={() => { void reload(); }} />

      <Dialogo opened={sairSemSalvar} onClose={() => setSairSemSalvar(false)} title={t('editor.sair-sem-salvar.titulo')}>
        <Stack gap="md" data-testid="unsaved-exit">
          <Text size="sm">{t(status === 'conflict' ? 'editor.sair-sem-salvar.conflito' : 'editor.sair-sem-salvar.falha')}</Text>
          <Group justify="flex-end" gap="xs">
            <Button size="xs" variant="default" onClick={() => setSairSemSalvar(false)}>{t('editor.sair-sem-salvar.continuar')}</Button>
            <Button size="xs" color="red" onClick={() => { discard(); onExit?.(); }}>{t('editor.sair-sem-salvar.sair')}</Button>
          </Group>
        </Stack>
      </Dialogo>
      <Dialogo opened={help} onClose={() => setHelp(false)} title={t('editor.atalho.titulo')}>
        <Table data-testid="shortcuts-help">
          <Table.Tbody>
            {(Object.entries(SHORTCUTS) as [ShortcutName, (typeof SHORTCUTS)[ShortcutName]][]).map(([name, s]) => (
              <Table.Tr key={name}><Table.Td>{t(s.label)}</Table.Td><Table.Td><Kbd>{keysLabel(s.keys)}</Kbd></Table.Td></Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      </Dialogo>
    </div>
  );
}

interface CabecalhoProps {
  store: EditorStore;
  state: EditorState;
  preview: boolean;
  onPreview: () => void;
  /** Editor do blueprint aberto. */
  blueprint: boolean;
  onBlueprint: () => void;
  settings: EditorSettings;
  onExit?: () => void;
  onHelp: () => void;
  onFilters: () => void;
  filterCount: number;
  onHistory: () => void;
  onPublish: () => void;
  /** Salvar como template do tenant (RFC-004, seção 4). */
  onSaveTemplate: () => void;
  /** "Exportar PNG", quando `export.image.enabled` está ligado. */
  exportButton: ReactNode;
  /** Gaveta do assistente aberta. */
  assistant: boolean;
  onAssistant: () => void;
}

function Cabecalho({ store, state, preview, onPreview, blueprint, onBlueprint, settings, onExit, onHelp, onFilters, filterCount, onHistory, onPublish, onSaveTemplate, exportButton, assistant, onAssistant }: CabecalhoProps) {
  const strong = useStrongColor();
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const [editing, setEditing] = useState(false);
  const [name, setName] = useState(state.doc.name);
  const commit = () => {
    setEditing(false);
    const v = name.trim();
    if (v && v !== state.doc.name) store.execute(renameDashboard(v));
    else setName(state.doc.name);
  };
  useEffect(() => { if (!editing) setName(state.doc.name); }, [state.doc.name, editing]);
  const scheme = state.doc.theme?.scheme === 'dark' ? 'dark' : 'light';

  return (
    <Group data-testid={state.doc.layout?.mode === 'canvas' ? 'canvas-header' : 'designer-header'} gap="xs" px="sm" py={6} wrap="wrap"
      style={{ gridColumn: '1 / -1', borderBottom: '1px solid var(--mantine-color-default-border)' }}>
      {editing
        ? <TextInput size="xs" value={name} autoFocus aria-label={t('editor.nome')} onChange={(e) => setName(e.currentTarget.value)}
            onBlur={commit} onKeyDown={(e) => { if (e.key === 'Enter') commit(); if (e.key === 'Escape') { setName(state.doc.name); setEditing(false); } }} />
        : <Button variant="subtle" size="compact-sm" fw={600} data-testid="dashboard-name" onClick={() => setEditing(true)}
            title={t('editor.renomear')}>{state.doc.name}</Button>}
      <Button size="xs" variant="default" data-testid="undo" disabled={!state.canUndo} onClick={() => store.undo()}>{t('editor.desfazer')}</Button>
      <Button size="xs" variant="default" data-testid="redo" disabled={!state.canRedo} onClick={() => store.redo()}>{t('editor.refazer')}</Button>
{/* Breakpoints e redefinir só existem na grade; no canvas, a tela tem tamanho fixo. */}
      {state.doc.layout?.mode !== 'canvas' && (<>
            <SegmentedControl size="xs" aria-label={t('editor.breakpoint')} value={state.breakpoint}
        onChange={(v) => store.setBreakpoint(v as EditorBreakpoint)}
        data={[{ value: 'lg', label: t('editor.bp.lg') }, { value: 'md', label: t('editor.bp.md') }, { value: 'xs', label: t('editor.bp.xs') }]} />
      <Menu position="bottom-start" withinPortal>
        <Tooltip label={t('editor.redefinir')} withArrow openDelay={300} events={{ hover: true, focus: true, touch: false }}>
          <Menu.Target><AcaoIcone icone="resetBreakpoint" padrao={DEFAULT_ICONS.resetBreakpoint} rotulo={t('editor.redefinir')} data-testid="reset-breakpoint" /></Menu.Target>
        </Tooltip>
        <Menu.Dropdown>
          {(['lg', 'md', 'xs'] as const).filter((bp) => bp !== state.breakpoint).map((bp) => (
            <Menu.Item key={bp} onClick={() => store.execute(resetBreakpoint(state.breakpoint, bp))}>
              {t('editor.redefinir-de', { alvo: t(`editor.bp.${state.breakpoint}`), origem: t(`editor.bp.${bp}`) })}
            </Menu.Item>
          ))}
        </Menu.Dropdown>
      </Menu>
      </>)}
      <SegmentedControl size="xs" aria-label={t('editor.tema-do-painel')} value={scheme}
        onChange={(v) => store.execute(setTheme({ scheme: v as 'light' | 'dark' }))}
        data={[{ value: 'light', label: t('editor.tema.claro') }, { value: 'dark', label: t('editor.tema.escuro') }]} />
      <BotaoIcone icone="filters" padrao={DEFAULT_ICONS.filters} rotulo={t('editor.filtros.botao', { n: filterCount })} contagem={filterCount} data-testid="open-filters" onClick={onFilters} />
      <div style={{ flex: 1 }} />
      <BotaoIcone icone="shortcuts" padrao={DEFAULT_ICONS.shortcuts} rotulo={t('editor.atalho.titulo')} variant="subtle" onClick={onHelp} />
      {settings['assistant.enabled'] !== false && <BotaoIcone icone="assistant" padrao={DEFAULT_ICONS.assistant} rotulo={t('editor.assistente')} data-testid="open-assistant"
        aria-pressed={assistant} variant={assistant ? 'light' : 'default'} onClick={onAssistant} />}
      {settings['blueprint.enabled'] !== false && (
        <BotaoIcone icone="blueprint" padrao={DEFAULT_ICONS.blueprint} rotulo={blueprint ? t('editor.voltar-ao-designer') : t('editor.blueprint')}
          data-testid="open-blueprint" aria-pressed={blueprint} variant={blueprint ? 'light' : 'default'} onClick={onBlueprint} />
      )}
      {/* Ativa, a pré-visualização fica destacada pela borda e pelo fundo na cor primária clara. */}
      <BotaoIcone icone="preview" padrao={DEFAULT_ICONS.preview} rotulo={t('editor.pre-visualizar')} aria-pressed={preview} variant={preview ? 'light' : 'default'}
        color={preview ? strong : undefined} style={preview ? { borderColor: `var(--mantine-color-${strong.replace('.', '-')})` } : undefined} onClick={onPreview} />
      {exportButton}
      <BotaoIcone icone="saveTemplate" padrao={DEFAULT_ICONS.saveTemplate} rotulo={t('editor.template.botao')} data-testid="save-template" onClick={onSaveTemplate} />
      <BotaoIcone icone="history" padrao={DEFAULT_ICONS.history} rotulo={t('editor.historico.botao')} data-testid="open-history" onClick={onHistory} />
      {/* Ação principal: borda na cor primária. */}
      <BotaoIcone icone="publish" padrao={DEFAULT_ICONS.publish} rotulo={t('editor.publicar')} data-testid="open-publish" onClick={onPublish}
        style={{ borderColor: `var(--mantine-color-${strong.replace('.', '-')})`, borderWidth: 2 }} />
      {onExit && <Button size="xs" variant="subtle" onClick={onExit}>{t('editor.sair')}</Button>}
    </Group>
  );
}


function Rodape({ chrome, columns, breakpoint, count, status, onRetry, onReload, canvas }: {
  chrome: ThemeTokens; columns: number; breakpoint: EditorBreakpoint; count: number; status: SaveStatus; onRetry: () => void; onReload: () => void;
  /** Canvas livre: tamanho da tela, zoom e encaixe, no lugar da grade e do breakpoint. */
  canvas?: { w: number; h: number; zoom: number; snap: number; onZoom: (z: number) => void };
}) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const dimmed = chrome.dimmed;
  // Cor do estado com contraste AA sobre o fundo do selo (tokens do pacote, não as cores claras do Mantine).
  const color = status === 'saved' ? chrome.positive : status === 'error' || status === 'conflict' ? chrome.negative : chrome.text;
  return (
    <Group data-testid="designer-footer" gap="md" px="sm" py={4} wrap="wrap"
      style={{ gridColumn: '1 / -1', borderTop: '1px solid var(--mantine-color-default-border)', fontSize: 12 }}>
      {canvas ? (
        <>
          <Text size="xs" style={{ color: dimmed }}>{t('editor.rodape.canvas', { w: canvas.w, h: canvas.h })}</Text>
          <Group gap={2} data-testid="canvas-zoom">
            <Button size="compact-xs" variant="subtle" aria-label={t('editor.zoom.menos')} onClick={() => canvas.onZoom(Math.max(0.1, Math.round((canvas.zoom - 0.1) * 100) / 100))}>−</Button>
            <Text size="xs" style={{ color: dimmed, minWidth: 64, textAlign: 'center' }}>{t('editor.zoom.valor', { n: Math.round(canvas.zoom * 100) })}</Text>
            <Button size="compact-xs" variant="subtle" aria-label={t('editor.zoom.mais')} onClick={() => canvas.onZoom(Math.min(4, Math.round((canvas.zoom + 0.1) * 100) / 100))}>+</Button>
            <Button size="compact-xs" variant="subtle" onClick={() => canvas.onZoom(1)}>{t('editor.zoom.real')}</Button>
          </Group>
          <Text size="xs" style={{ color: dimmed }}>{t('editor.rodape.encaixe', { n: canvas.snap })}</Text>
        </>
      ) : (
        <>
          <Text size="xs" style={{ color: dimmed }}>{t('editor.rodape.grade', { n: columns })}</Text>
          <Text size="xs" style={{ color: dimmed }}>{t('editor.rodape.breakpoint', { bp: breakpoint })}</Text>
        </>
      )}
      <Text size="xs" style={{ color: dimmed }}>{t('editor.rodape.widgets', { n: count })}</Text>
      <Group gap={6} aria-live="polite" data-testid="save-status" data-status={status}>
        <Badge size="sm" variant="light" styles={{ root: { background: chrome.hover, color, textTransform: 'none' } }}>{t(`editor.salvamento.${status}`)}</Badge>
        {status === 'error' && <Button size="compact-xs" variant="subtle" onClick={onRetry}>{t('widget.tentar-de-novo')}</Button>}
        {status === 'conflict' && <Button size="compact-xs" variant="light" color="orange" onClick={onReload}>{t('editor.recarregar')}</Button>}
      </Group>
    </Group>
  );
}

/** Onde o widget fica (ADR-022): a grade do painel ou o slot de uma estrutura. Mudar é um comando. */
function PosicaoDoWidget({ store, doc, id }: { store: EditorStore; doc: Dashboard; id: string }) {
  const { i18n, widgets: registry } = useArchBoard();
  const t = i18n.t;
  const w = (doc.widgets ?? []).find((x) => x.id === id);
  if (!w) return null;
  // Não pode ir para dentro de si mesmo nem de um descendente.
  const blocked = withDescendants(doc, [id]);
  const nameOf = (x: DashboardWidget) => x.name ?? (typeof x.props?.title === 'string' && x.props.title ? x.props.title : resolveText(registry.get(x.type)?.name ?? x.type, i18n));
  const options: { value: string; label: string }[] = [{ value: '', label: t('editor.posicao.painel') }];
  for (const s of doc.widgets ?? []) {
    if (blocked.has(s.id) || registry.get(s.type)?.category !== 'structure') continue;
    const slots = s.type === 'tabs' ? s.props?.tabs : s.type === 'carousel' ? s.props?.pages : undefined;
    if (Array.isArray(slots)) {
      for (const sl of slots as { key: string; label?: unknown }[]) {
        options.push({ value: JSON.stringify({ id: s.id, slot: sl.key }), label: `${nameOf(s)} › ${typeof sl.label === 'string' ? sl.label : sl.key}` });
      }
    } else {
      options.push({ value: JSON.stringify({ id: s.id }), label: nameOf(s) });
    }
  }
  const current = w.parent ? JSON.stringify(w.parent.slot ? { id: w.parent.id, slot: w.parent.slot } : { id: w.parent.id }) : '';
  return (
    <Select size="xs" label={t('editor.posicao.titulo')} data={options} value={current} allowDeselect={false}
      onChange={(v) => {
        if (v === null || v === current) return;
        store.execute(moveToParent(id, v === '' ? undefined : JSON.parse(v) as { id: string; slot?: string }));
      }} />
  );
}
