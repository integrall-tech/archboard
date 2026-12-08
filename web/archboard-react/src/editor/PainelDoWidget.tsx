// Painel direito de um widget (tarefas 4.1 e 4.3): Dados, Estilo (campos do `configSchema` e o cartão)
// e Interação (filtro cruzado sem blueprint). Toda alteração é comando desfazível.
import { Alert, ColorInput, NumberInput, Select, Stack, Switch, Tabs, Text, Title } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { resolveText } from '../contrato/texto';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard, DashboardWidget } from '../modelo';
import { setInteraction, setWidgetProp, setWidgetStyle } from './comandos';
import { CampoConfig } from './formulario/CampoConfig';
import { getPath } from './formulario/caminho';
import type { EditorStore } from './store';
import type { ReactNode } from 'react';

interface Props {
  store: EditorStore;
  doc: Dashboard;
  widget: DashboardWidget;
  chrome: ThemeTokens;
  /** Conteúdo da aba Dados (tarefa 4.2). */
  dados: ReactNode;
  /** Ações e posição, que ficam no fim da aba Estilo. */
  acoes: ReactNode;
  /** Aba aberta (Dados, Estilo ou Interação): fica no editor, para não voltar ao padrão ao trocar de widget. */
  aba: AbaDoWidget;
  onAba: (aba: AbaDoWidget) => void;
}

export type AbaDoWidget = 'data' | 'style' | 'inter';

export function PainelDoWidget({ store, doc, widget, chrome, dados, acoes, aba, onAba }: Props) {
  const { i18n, widgets: registry } = useArchBoard();
  const t = i18n.t;
  const def = registry.get(widget.type);
  const props = (widget.props ?? {}) as Record<string, unknown>;
  const defaults = (def?.defaultProps ?? {}) as Record<string, unknown>;
  const style = (widget.style ?? {}) as Record<string, unknown>;
  const setStyle = (key: string, value: unknown) => store.execute(setWidgetStyle(widget.id, key, value));
  const num = (v: unknown) => (typeof v === 'number' ? v : '');
  const selectEvent = def?.events.some((e) => e.name === 'select');
  const linked = widget.interactions?.find((i) => i.event === 'select')?.variable ?? null;

  // Widget sem versão nativa no app (tarefa 6.2 do add-flutter-renderer; `mobile.unsupported-widget`).
  const soWeb = def !== undefined && !def.platforms.includes('flutter');

  return (
    <>
      {soWeb && (
        <Alert m="xs" p="xs" color="yellow" variant="light" data-testid="widget-web-only">
          <Text size="xs">{t('editor.direito.so-web')}</Text>
        </Alert>
      )}
      <Tabs value={aba} onChange={(v) => v && onAba(v as AbaDoWidget)} keepMounted={false}>
        <Tabs.List grow>
          <Tabs.Tab value="data">{t('editor.direito.dados')}</Tabs.Tab>
          <Tabs.Tab value="style">{t('editor.direito.estilo')}</Tabs.Tab>
          <Tabs.Tab value="inter">{t('editor.direito.interacao')}</Tabs.Tab>
        </Tabs.List>
        <Tabs.Panel value="data" p="xs">{dados}</Tabs.Panel>
        <Tabs.Panel value="style" p="xs">
          <Stack gap="xs" data-testid="widget-form">
            <Title order={6}>{def ? resolveText(def.name, i18n) : widget.type} · {widget.id}</Title>
            {(def?.configSchema.tabs ?? []).map((tab) => (
              <Stack key={tab.key} gap={6}>
                {tab.fields.length > 0 && <Text size="xs" fw={600} style={{ color: chrome.dimmed }}>{resolveText(tab.label, i18n)}</Text>}
                {tab.fields.map((f) => (
                  <CampoConfig key={f.path} field={f} value={getPath(props, f.path)} fallback={getPath(defaults, f.path)}
                    widget={{ type: widget.type, props }} variables={doc.variables}
                    onChange={(v) => store.execute(setWidgetProp(widget.id, f.path, v))} />
                ))}
              </Stack>
            ))}
            <Text size="xs" fw={600} style={{ color: chrome.dimmed }}>{t('editor.estilo.cartao')}</Text>
            <ColorInput size="xs" format="hex" eyeDropperButtonProps={{ 'aria-label': t('editor.estilo.conta-gotas') }} label={t('editor.estilo.fundo')} value={(style.background as string) ?? ''} onChangeEnd={(v) => setStyle('background', v || undefined)} />
            <ColorInput size="xs" format="hex" eyeDropperButtonProps={{ 'aria-label': t('editor.estilo.conta-gotas') }} label={t('editor.estilo.cor-texto')} value={(style.textColor as string) ?? ''} onChangeEnd={(v) => setStyle('textColor', v || undefined)} />
            <ColorInput size="xs" format="hex" eyeDropperButtonProps={{ 'aria-label': t('editor.estilo.conta-gotas') }} label={t('editor.estilo.cor-borda')} value={(style.borderColor as string) ?? ''} onChangeEnd={(v) => setStyle('borderColor', v || undefined)} />
            <NumberInput size="xs" min={0} label={t('editor.estilo.borda')} value={num(style.borderWidth)} onChange={(v) => setStyle('borderWidth', typeof v === 'number' ? v : undefined)} />
            <NumberInput size="xs" min={0} label={t('editor.estilo.raio')} value={num(style.radius)} onChange={(v) => setStyle('radius', typeof v === 'number' ? v : undefined)} />
            <NumberInput size="xs" min={0} label={t('editor.estilo.espacamento')} value={num(style.padding)} onChange={(v) => setStyle('padding', typeof v === 'number' ? v : undefined)} />
            <Switch size="sm" label={t('editor.estilo.mostrar-titulo')} checked={style.showTitle !== false}
              onChange={(e) => setStyle('showTitle', e.currentTarget.checked ? undefined : false)} />
            {acoes}
          </Stack>
        </Tabs.Panel>
        <Tabs.Panel value="inter" p="xs">
          <Stack gap="xs">
            <Text size="xs" fw={600} style={{ color: chrome.dimmed }}>{t('editor.interacao.filtro-cruzado')}</Text>
            {selectEvent
              ? <Select size="xs" label={t('editor.interacao.ao-selecionar')} value={linked ?? ''} allowDeselect={false}
                  data={[{ value: '', label: t('editor.interacao.nada') },
                    ...(doc.variables ?? []).map((v) => ({ value: v.key, label: t('editor.interacao.gravar-em', { key: v.key }) }))]}
                  onChange={(v) => store.execute(setInteraction(widget.id, 'select', v || undefined))} />
              : <Text size="sm" style={{ color: chrome.dimmed }}>{t('editor.interacao.sem-selecao')}</Text>}
          </Stack>
        </Tabs.Panel>
      </Tabs>
    </>
  );
}
