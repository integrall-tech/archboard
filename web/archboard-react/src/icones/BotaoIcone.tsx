// Botão só com ícone e dica com o nome da ação (RFC-003, seção 5.1). O nome também é o rótulo acessível
// (aria-label), e a dica aparece no foco do teclado, não só no ponteiro. A dica fica num invólucro para
// continuar valendo com o botão desabilitado, que não recebe eventos.
import { forwardRef, type ReactNode } from 'react';
import { ActionIcon, Indicator, Tooltip, type ActionIconProps } from '@mantine/core';
import { useIcone, type ArchBoardIconName } from './nomes';

export const TAMANHO_BOTAO = 36;
export const TAMANHO_ICONE = 24;

type Props = Omit<ActionIconProps, 'children' | 'size'> & {
  icone: ArchBoardIconName;
  /** Ícone padrão, quando o hospedeiro não troca este nome. */
  padrao: string;
  rotulo: string;
  onClick?: () => void;
  /** Contagem em selo (ex.: filtros); zero ou ausente, sem selo. */
  contagem?: number;
  'data-testid'?: string;
  'aria-pressed'?: boolean;
};

/** O ActionIcon com o ícone; usado direto como alvo de Menu (que precisa de ref). */
export const AcaoIcone = forwardRef<HTMLButtonElement, Props>(function AcaoIcone({ icone, padrao, rotulo, contagem: _c, ...props }, ref) {
  const desenho = useIcone(icone, TAMANHO_ICONE, padrao);
  return (
    <ActionIcon ref={ref} size={TAMANHO_BOTAO} radius="md" variant="default" aria-label={rotulo} {...props}>
      {desenho}
    </ActionIcon>
  );
});

export function BotaoIcone(props: Props) {
  let botao: ReactNode = <AcaoIcone {...props} />;
  if (props.contagem) botao = <Indicator label={props.contagem} size={16} offset={4} color="dark.6">{botao}</Indicator>;
  return (
    <Tooltip label={props.rotulo} withArrow openDelay={300} events={{ hover: true, focus: true, touch: false }}>
      <span style={{ display: 'inline-flex' }}>{botao}</span>
    </Tooltip>
  );
}

