// Ícones da barra do editor por nome (RFC-003, seção 5.1). O hospedeiro troca qualquer um pela propriedade
// `icons` do ArchBoardProvider: texto é URL de imagem; qualquer outro valor é um elemento React desenhado
// como veio. O que não for informado fica com o padrão da marca.
import type { ReactNode } from 'react';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { Icone } from './Icone';
import { assistente, atualizar, exportarImagem, ferramentas, filtrar, hierarquia, historico, publicar, visualizar } from './imagens';

export type ArchBoardIconName =
  | 'resetBreakpoint' | 'filters' | 'shortcuts' | 'assistant' | 'blueprint' | 'preview' | 'exportImage' | 'history' | 'publish';

/** Troca de ícones pelo hospedeiro: URL de imagem ou elemento React, por nome. */
export type ArchBoardIcons = Partial<Record<ArchBoardIconName, string | ReactNode>>;

export const DEFAULT_ICONS: Readonly<Record<ArchBoardIconName, string>> = {
  resetBreakpoint: atualizar,
  filters: filtrar,
  shortcuts: ferramentas,
  assistant: assistente,
  blueprint: hierarquia,
  preview: visualizar,
  exportImage: exportarImagem,
  history: historico,
  publish: publicar,
};

/** O ícone a desenhar: o do hospedeiro, se houver, ou o padrão; sempre na caixa do tamanho pedido. */
export function useIcone(nome: ArchBoardIconName, tamanho: number): ReactNode {
  const { icons } = useArchBoard();
  const doHospedeiro = icons[nome];
  if (doHospedeiro === undefined || doHospedeiro === null) return <Icone src={DEFAULT_ICONS[nome]} tamanho={tamanho} />;
  if (typeof doHospedeiro === 'string') return <Icone src={doHospedeiro} tamanho={tamanho} />;
  return (
    <span aria-hidden style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center', width: tamanho, height: tamanho }}>
      {doHospedeiro}
    </span>
  );
}
