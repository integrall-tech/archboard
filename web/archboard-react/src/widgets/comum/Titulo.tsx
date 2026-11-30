import { Text } from '@mantine/core';
import { useTranslator } from '../../provider/ArchBoardProvider';
import { resolveText } from '../../contrato/texto';
import type { I18nText, ResolvedTheme } from '../../contrato/widget';

/** Título opcional no topo do widget (RFC-003, seção 4.1). */
export function Titulo({ text, theme }: { text: I18nText | undefined; theme: ResolvedTheme }) {
  const i18n = useTranslator();
  if (text === undefined || text === '') return null;
  return (
    <Text size="sm" fw={500} truncate style={{ color: theme.tokens.dimmed, fontFamily: theme.tokens.fontFamily, alignSelf: 'stretch', flexShrink: 0 }}>
      {resolveText(text, i18n)}
    </Text>
  );
}

/** Tamanho de fonte do número de destaque, para caber na largura e na altura do widget. */
export function headlineSize(text: string, width: number, height: number): number {
  const byWidth = width / Math.max(3, text.length * 0.6);
  return Math.round(Math.max(14, Math.min(height * 0.36, byWidth, 72)));
}
