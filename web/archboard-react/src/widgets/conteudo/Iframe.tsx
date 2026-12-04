// Widget `iframe` (RFC-003, seção 4; add-templates-packages-server, A.3). Só `https` com origem em
// `widgets.iframe-allowed-origins` do tenant: o núcleo confere ao salvar e ao publicar, e o widget confere de
// novo antes de abrir. Sempre com `sandbox`, nunca com `allow-same-origin`: o conteúdo não alcança a página.
import { useEffect, useState } from 'react';
import { Box, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { ApiClient } from '../../api/cliente';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, catalogWidget } from '../comum/definir';
import { Titulo } from '../comum/Titulo';

export interface IframeProps {
  title?: I18nText;
  /** Endereço `https`; a origem precisa estar na lista do tenant. */
  url?: string;
  /** Descrição do conteúdo para leitores de tela (atributo `title` do iframe). */
  label?: I18nText;
  /** Liga `allow-scripts` no sandbox; `allow-same-origin` nunca é ligado. */
  allowScripts?: boolean;
}

/** Origem `https://host[:porta]` da url; `null` se não é `https` ou tem usuário e senha. */
export function iframeOrigin(url: string | undefined | null): string | null {
  if (!url) return null;
  try {
    const u = new URL(url.trim());
    if (u.protocol !== 'https:' || u.username || u.password || !u.hostname) return null;
    return u.origin;
  } catch {
    return null;
  }
}

export function iframeAllowed(url: string | undefined, allowed: readonly string[]): boolean {
  const o = iframeOrigin(url);
  return o !== null && allowed.some((a) => iframeOrigin(a) === o);
}

// Uma busca dos parâmetros por cliente, compartilhada por todos os iframes da página.
const origensPorCliente = new WeakMap<ApiClient, Promise<string[]>>();
function origensPermitidas(api: ApiClient): Promise<string[]> {
  let p = origensPorCliente.get(api);
  if (!p) {
    p = api.getViewerSettings().then((s) => {
      const v = s['widgets.iframe-allowed-origins'];
      return Array.isArray(v) ? v.filter((x): x is string => typeof x === 'string') : [];
    }, () => []);
    origensPorCliente.set(api, p);
  }
  return p;
}

function Iframe({ props, theme, mode }: WidgetRenderProps<IframeProps>) {
  const { api, i18n } = useArchBoard();
  const [origens, setOrigens] = useState<string[] | null>(null);
  useEffect(() => {
    let vivo = true;
    void origensPermitidas(api).then((o) => { if (vivo) setOrigens(o); });
    return () => { vivo = false; };
  }, [api]);

  const url = props.url?.trim();
  const label = props.label ? resolveText(props.label, i18n) : i18n.t('widget.iframe.rotulo-padrao');
  const estado = !url ? 'empty' : origens === null ? 'loading' : iframeAllowed(url, origens) ? 'ready' : 'blocked';
  return (
    <Stack h="100%" gap={4} p={props.title ? 'xs' : 0} data-iframe-state={estado}>
      <Titulo text={props.title} theme={theme} />
      <Box style={{ flex: 1, minHeight: 0, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
        {estado === 'ready' && (
          <iframe src={url} title={label} sandbox={props.allowScripts ? 'allow-scripts' : ''} referrerPolicy="no-referrer"
            loading="lazy"
            // No editor, o clique é para selecionar e arrastar o widget, não para o conteúdo.
            style={{ width: '100%', height: '100%', border: 0, display: 'block', pointerEvents: mode === 'edit' ? 'none' : 'auto' }} />
        )}
        {estado === 'empty' && <Text size="sm" style={{ color: theme.tokens.dimmed }}>{i18n.t('widget.iframe.vazio')}</Text>}
        {estado === 'blocked' && (
          <Text size="sm" role="alert" ta="center" px="sm" style={{ color: theme.tokens.dimmed }}>
            {i18n.t('widget.iframe.bloqueado', { origin: iframeOrigin(url) ?? url ?? '' })}
          </Text>
        )}
      </Box>
    </Stack>
  );
}

export const iframe = catalogWidget<IframeProps>({
  type: 'iframe', category: 'content', icon: 'iframe',
  defaultSize: { grid: { w: 12, h: 12 }, canvas: { w: 640, h: 360 } },
  minSize: { grid: { w: 3, h: 3 }, canvas: { w: 120, h: 80 } },
  defaultProps: { allowScripts: false },
  fields: [FIELD.title,
    { path: 'url', label: 'widget.config.endereco', kind: 'text' },
    { path: 'label', label: 'widget.config.descricao-acessivel', kind: 'text' },
    { path: 'allowScripts', label: 'widget.config.permitir-scripts', kind: 'boolean' }],
  render: Iframe,
});
