// Ícones da barra do editor por nome (RFC-003, seção 5.1). O hospedeiro troca qualquer um pela propriedade
// `icons` do ArchBoardProvider: texto é URL de imagem; qualquer outro valor é um elemento React desenhado
// como veio. O que não for informado fica com o padrão da marca.
import type { ReactNode } from 'react';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { Icone } from './Icone';
import { assistente, atualizar, exportarImagem, ferramentas, filtrar, hierarquia, historico, pasta, publicar, visualizar } from './imagens';

export type ArchBoardIconName =
  | 'resetBreakpoint' | 'filters' | 'shortcuts' | 'assistant' | 'blueprint' | 'preview' | 'exportImage' | 'history' | 'publish' | 'saveTemplate'
  | 'componentsTab' | 'layersTab' | 'datasetsTab' | 'variablesTab';

/** Nomes com padrão neste módulo; as abas têm o padrão no módulo do editor (icones/editor.tsx). */
export type NomeDaBarra = Exclude<ArchBoardIconName, 'componentsTab' | 'layersTab' | 'datasetsTab' | 'variablesTab'>;

/**
 * Troca de ícones pelo hospedeiro: URL de imagem ou elemento React, por nome. O ícone de um tipo de widget
 * na biblioteca usa a chave `widget:<tipo>` (ex.: `widget:line`).
 */
export type ArchBoardIcons = Partial<Record<ArchBoardIconName | `widget:${string}`, string | ReactNode>>;

export const DEFAULT_ICONS: Readonly<Record<NomeDaBarra, string>> = {
  resetBreakpoint: atualizar,
  filters: filtrar,
  shortcuts: ferramentas,
  assistant: assistente,
  blueprint: hierarquia,
  preview: visualizar,
  exportImage: exportarImagem,
  history: historico,
  publish: publicar,
  saveTemplate: pasta,
};

/** O ícone a desenhar: o do hospedeiro, se houver, ou o padrão; sempre na caixa do tamanho pedido. */
/**
 * O ícone de um nome: o do hospedeiro, se houver, ou o padrão que quem chama informa. O padrão vem de fora
 * (e não de DEFAULT_ICONS aqui dentro) para que o visualizador, que só usa o de exportar, não leve os outros.
 */
export function useIcone(nome: ArchBoardIconName, tamanho: number, padrao: string): ReactNode {
  const { icons } = useArchBoard();
  return desenhar(icons[nome], padrao, tamanho);
}

export function desenhar(doHospedeiro: string | ReactNode | undefined, padrao: string, tamanho: number): ReactNode {
  if (doHospedeiro === undefined || doHospedeiro === null) return <Icone src={padrao} tamanho={tamanho} />;
  if (typeof doHospedeiro === 'string') return <Icone src={doHospedeiro} tamanho={tamanho} />;
  return (
    <span aria-hidden style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center', width: tamanho, height: tamanho }}>
      {doHospedeiro}
    </span>
  );
}
