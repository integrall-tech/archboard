// Diálogo das telas e do editor: Modal do Mantine com o nome do botão de fechar (ele não tem texto) e o
// texto secundário de contraste AA (o "dimmed" do Mantine fica abaixo de 4,5:1).
import { Modal, type ModalProps } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { useChrome } from './useChrome';

export function Dialogo({ styles, ...props }: ModalProps) {
  const { i18n } = useArchBoard();
  const chrome = useChrome();
  return (
    <Modal closeButtonProps={{ 'aria-label': i18n.t('editor.fechar') }}
      styles={{ ...(styles as object), content: { ['--mantine-color-dimmed' as string]: chrome.dimmed } }} {...props} />
  );
}
