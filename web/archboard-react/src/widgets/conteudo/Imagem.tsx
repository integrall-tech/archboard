// Widget `image` (RFC-003, seção 4.1; add-templates-packages-server, A.2): só arquivos do repositório do
// tenant, por id. O arquivo vem pelo cliente da API, com o token, e vira uma URL `blob:` local; URL
// externa nunca é usada.
import { useEffect, useState } from 'react';
import { Box, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { I18nText, WidgetRenderProps } from '../../contrato/widget';
import { FIELD, catalogWidget } from '../comum/definir';
import { Titulo } from '../comum/Titulo';

export interface ImageProps {
  title?: I18nText;
  /** Id do arquivo no repositório do tenant. */
  asset?: string;
  /** Texto alternativo; sem ele, a imagem é decorativa. */
  alt?: I18nText;
  fit?: 'contain' | 'cover' | 'fill';
}

type Estado = { status: 'empty' } | { status: 'loading' } | { status: 'ready'; url: string } | { status: 'error' };

function Imagem({ props, theme }: WidgetRenderProps<ImageProps>) {
  const { api, i18n } = useArchBoard();
  const [estado, setEstado] = useState<Estado>({ status: props.asset ? 'loading' : 'empty' });

  useEffect(() => {
    if (!props.asset) { setEstado({ status: 'empty' }); return; }
    const ctrl = new AbortController();
    let url: string | undefined;
    setEstado({ status: 'loading' });
    api.getAssetContent(props.asset, { signal: ctrl.signal })
      .then((blob) => {
        if (ctrl.signal.aborted) return;
        url = URL.createObjectURL(blob);
        setEstado({ status: 'ready', url });
      })
      .catch(() => { if (!ctrl.signal.aborted) setEstado({ status: 'error' }); });
    return () => { ctrl.abort(); if (url) URL.revokeObjectURL(url); };
  }, [api, props.asset]);

  const alt = props.alt ? resolveText(props.alt, i18n) : '';
  return (
    <Stack h="100%" gap={4} p={props.title ? 'xs' : 0} data-image-state={estado.status}>
      <Titulo text={props.title} theme={theme} />
      <Box style={{ flex: 1, minHeight: 0, display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
        {estado.status === 'ready' && (
          <img src={estado.url} alt={alt} style={{ width: '100%', height: '100%', objectFit: props.fit ?? 'contain', display: 'block' }} />
        )}
        {estado.status === 'empty' && <Text size="sm" style={{ color: theme.tokens.dimmed }}>{i18n.t('widget.imagem.vazia')}</Text>}
        {estado.status === 'error' && <Text size="sm" role="alert" style={{ color: theme.tokens.dimmed }}>{i18n.t('widget.imagem.erro')}</Text>}
      </Box>
    </Stack>
  );
}

export const image = catalogWidget<ImageProps>({
  type: 'image', category: 'content', icon: 'image',
  defaultSize: { grid: { w: 6, h: 8 }, canvas: { w: 320, h: 200 } },
  minSize: { grid: { w: 2, h: 2 }, canvas: { w: 40, h: 40 } },
  defaultProps: { fit: 'contain' },
  fields: [FIELD.title,
    { path: 'asset', label: 'widget.config.arquivo', kind: 'custom', editor: 'asset' },
    { path: 'alt', label: 'widget.config.texto-alternativo', kind: 'text' },
    { path: 'fit', label: 'widget.config.ajuste', kind: 'select', options: [
      { value: 'contain', label: 'widget.imagem.contain' }, { value: 'cover', label: 'widget.imagem.cover' },
      { value: 'fill', label: 'widget.imagem.fill' }] }],
  render: Imagem,
});
