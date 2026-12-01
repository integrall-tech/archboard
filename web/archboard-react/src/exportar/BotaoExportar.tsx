// Botão de exportar como imagem, comum ao editor e ao visualizador. Some quando o tenant desliga
// `export.image.enabled` (quem decide é quem monta o botão, com o valor efetivo do parâmetro).
import { useState, type RefObject } from 'react';
import { Button, Text } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { EXPORT_IGNORE, exportPng } from './exportar';
import { Icone } from '../icones/Icone';
import { exportarImagem } from '../icones/imagens';

interface Props {
  target: RefObject<HTMLElement | null>;
  name: string;
  background: string;
  /** Antes de gerar (ex.: o editor limpa a seleção). */
  before?: () => Promise<void> | void;
}

export function BotaoExportar({ target, name, background, before }: Props) {
  const { i18n } = useArchBoard();
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);
  return (
    <span {...{ [EXPORT_IGNORE]: '' }} style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
      <Button size="xs" variant="default" data-testid="export-image" loading={busy} leftSection={<Icone src={exportarImagem} />}
        onClick={async () => {
          if (!target.current) return;
          setBusy(true);
          setFailed(false);
          try {
            await before?.();
            await exportPng(target.current, { name, background });
          } catch {
            setFailed(true);
          } finally {
            setBusy(false);
          }
        }}>{i18n.t('exportar.botao')}</Button>
      {failed && <Text size="xs" role="alert">{i18n.t('exportar.falhou')}</Text>}
    </span>
  );
}
