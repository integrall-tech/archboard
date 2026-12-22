// Invólucro de widget (tarefa 2.3): acha a definição no registro do provider, mede o espaço, mostra
// carregamento, vazio e erro, e isola falhas de renderização num limite de erro por widget. O widget
// só é chamado com dados prontos (ou sem dataset) e não sabe em que modo de layout está (ADR-004).
import { useCallback, useMemo, useState, type CSSProperties, type ReactNode } from 'react';
import { Alert, Button, Center, Loader, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { LimiteDeErro } from './LimiteDeErro';
import { useMeasure } from './medida';
import type { LiveState, ResolvedTheme, WidgetData } from '../contrato/widget';
import type { DashboardWidget } from '../modelo';
import type { AnyWidgetDefinition } from '../registro/registro';
import { resolveRoles } from '../widgets/comum/papeis';
import { resolveText } from '../contrato/texto';

export interface WidgetFrameProps {
  widget: DashboardWidget;
  data: WidgetData;
  theme: ResolvedTheme;
  mode?: 'edit' | 'view';
  /** Nova tentativa de buscar os dados deste widget. */
  onRetry?: () => void;
  /** Eventos que o widget emite (blueprint, pacote add-blueprint). */
  onEvent?: (widgetId: string, event: string, payload?: unknown) => void;
  /** Falha de renderização, para o hospedeiro registrar. */
  onRenderError?: (widgetId: string, error: unknown) => void;
  style?: CSSProperties;
}

/** Estado visível do invólucro, também em `data-state` para testes e estilo. */
export type FrameState = 'loading' | 'empty' | 'error' | 'ready' | 'needs-config' | 'unknown-type' | 'unsupported-version' | 'render-error';

/** Props do painel na versão do widget registrado: migra as antigas e completa com os padrões. */
export function widgetProps(def: AnyWidgetDefinition, widget: DashboardWidget): Record<string, unknown> | null {
  if (widget.typeVersion > def.typeVersion) return null;
  const stored = widget.props ?? {};
  const migrated = widget.typeVersion < def.typeVersion && def.migrate ? def.migrate(stored, widget.typeVersion) : stored;
  const merged = { ...(def.defaultProps as Record<string, unknown>), ...(migrated as Record<string, unknown>) };
  // `style.showTitle: false` esconde o título do widget (RFC-003, seção 4.1).
  if (widget.style?.showTitle === false) delete merged.title;
  return merged;
}

export function WidgetFrame(p: WidgetFrameProps) {
  const { widget, data, theme, mode = 'view', onRetry, onEvent, onRenderError } = p;
  const { widgets, i18n } = useArchBoard();
  const { ref, width, height } = useMeasure<HTMLDivElement>();
  const [tentativa, setTentativa] = useState(0);
  const def = widgets.get(widget.type);

  const props = useMemo(() => (def ? widgetProps(def, widget) : null), [def, widget]);
  // Ligação dos campos (RFC-003, seção 4.1): papéis resolvidos com o data.mapping do painel.
  const roles = useMemo(
    () => (def && (data.status === 'ready' || data.status === 'empty') ? resolveRoles(def.dataContract, widget.data?.mapping, data) : null),
    [def, widget.data?.mapping, data],
  );
  const resolvedData = useMemo<WidgetData>(
    () => (roles && (data.status === 'ready' || data.status === 'empty') ? { ...data, mapping: roles.mapping } : data),
    [data, roles],
  );
  const emit = useCallback((event: string, payload?: unknown) => onEvent?.(widget.id, event, payload), [onEvent, widget.id]);

  let state: FrameState;
  let content: ReactNode;
  const aviso = (texto: string, s: FrameState) => {
    state = s;
    content = <Center h="100%" p="xs"><Text size="sm" c="dimmed" ta="center">{texto}</Text></Center>;
  };

  if (!def) {
    aviso(i18n.t('widget.tipo-desconhecido', { type: widget.type }), 'unknown-type');
  } else if (!props) {
    aviso(i18n.t('widget.versao-nova', { type: widget.type, version: widget.typeVersion, known: def.typeVersion }), 'unsupported-version');
  } else if (data.status === 'loading') {
    state = 'loading';
    content = <Center h="100%"><Loader size="sm" aria-label={i18n.t('widget.carregando')} /></Center>;
  } else if (data.status === 'empty') {
    aviso(i18n.t('widget.vazio'), 'empty');
  } else if (data.status === 'error') {
    state = 'error';
    content = (
      <Center h="100%" p="xs">
        <Stack gap="xs" align="center" role="alert">
          <Text size="sm" fw={500} ta="center">{i18n.t('widget.erro.titulo')}</Text>
          <Text size="xs" c="dimmed" ta="center">{data.error.message}</Text>
          {onRetry && <Button size="xs" variant="light" onClick={onRetry}>{i18n.t('widget.tentar-de-novo')}</Button>}
        </Stack>
      </Center>
    );
  } else if (roles && roles.missing.length > 0 && def.dataContract) {
    const labels = roles.missing.map((k) => {
      const role = def.dataContract!.roles.find((r) => r.key === k);
      return role ? resolveText(role.label, i18n) : k;
    });
    aviso(i18n.t('widget.configurar', { roles: labels.join(', ') }), 'needs-config');
  } else {
    state = 'ready';
    const Render = def.render;
    content = (
      <LimiteDeErro
        resetKey={`${tentativa}|${data.updatedAt ?? ''}`}
        onError={(e) => onRenderError?.(widget.id, e)}
        fallback={() => (
          <Center h="100%" p="xs">
            <Alert variant="light" color="red" role="alert" data-state="render-error">
              <Stack gap="xs" align="center">
                <Text size="sm">{i18n.t('widget.erro.exibir')}</Text>
                <Button size="xs" variant="light" onClick={() => setTentativa((n) => n + 1)}>{i18n.t('widget.tentar-de-novo')}</Button>
              </Stack>
            </Alert>
          </Center>
        )}
      >
        {width > 0 && height > 0 && (
          // Conteúdo identificado pelo id do widget (spec widgets, "Conteúdo identificado pelo id").
          <div data-testid={widget.id} style={{ width: '100%', height: '100%' }}>
            <Render props={props} style={widget.style ?? {}} data={resolvedData} size={{ width, height }} theme={theme} mode={mode} emit={emit} />
          </div>
        )}
      </LimiteDeErro>
    );
  }

  return (
    <div
      ref={ref}
      data-testid={`widget-${widget.id}`}
      data-widget-type={widget.type}
      data-state={state!}
      // Código do erro de dados, para a página de desenho (ADR-031, item 5) não enviar um painel incompleto.
      data-error-code={state! === 'error' && data.status === 'error' ? data.error.code : undefined}
      aria-busy={state! === 'loading' || undefined}
      style={{ width: '100%', height: '100%', overflow: 'hidden', position: 'relative', ...p.style }}
    >
      {content!}
      {data.live && <IndicadorAoVivo live={data.live} />}
    </div>
  );
}

/**
 * Sinal do canal de tempo real no canto do widget (ADR-011): verde ao vivo, âmbar reconectando, com anel quando
 * a última entrega foi amostrada. O texto fica no rótulo acessível e na dica.
 */
function IndicadorAoVivo({ live }: { live: LiveState }) {
  const { i18n } = useArchBoard();
  const chave = live.state === 'connected' ? (live.sampled ? 'widget.ao-vivo.amostrado' : 'widget.ao-vivo.conectado') : 'widget.ao-vivo.reconectando';
  const cor = live.state === 'connected' ? '#2f9e44' : '#f08c00';
  return (
    <span role="status" aria-label={i18n.t(chave)} title={i18n.t(chave)} data-live={live.state} data-sampled={live.sampled || undefined}
      style={{ position: 'absolute', top: 6, right: 6, width: 8, height: 8, borderRadius: '50%', background: cor, pointerEvents: 'auto',
        boxShadow: live.sampled ? `0 0 0 2px ${cor}55` : undefined }} />
  );
}
