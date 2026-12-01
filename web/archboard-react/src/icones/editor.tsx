// Ícones que só o editor usa: abas do painel esquerdo e ícones dos tipos de widget na biblioteca. Ficam
// fora de icones/nomes.tsx para que um hospedeiro que só usa o visualizador não leve os 32 ícones da
// biblioteca no bundle.
import type { ReactNode } from 'react';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { camadas, grafico } from './imagens';
import { desenhar, useIcone, type ArchBoardIconName } from './nomes';
import { WIDGET_ICONS } from './widgets';

type NomeDeAba = 'componentsTab' | 'layersTab' | 'datasetsTab' | 'variablesTab';

// Função, e não objeto no topo do módulo: ler WIDGET_ICONS.datasets no topo impediria o bundler do
// hospedeiro de descartar o mapa quando só o visualizador é usado.
function padraoDaAba(nome: NomeDeAba): string {
  switch (nome) {
    case 'componentsTab': return grafico;
    case 'layersTab': return camadas;
    case 'datasetsTab': return WIDGET_ICONS.datasets!;
    default: return WIDGET_ICONS.variables!;
  }
}

/** Conteúdo de aba com ícone em cima e o rótulo embaixo (painel esquerdo do editor). */
export function AbaComIcone({ icone, rotulo }: { icone: NomeDeAba; rotulo: string }) {
  const desenho = useIcone(icone as ArchBoardIconName, 26, padraoDaAba(icone));
  return (
    <span style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 2, fontSize: 11, lineHeight: 1.2 }}>
      {desenho}
      <span>{rotulo}</span>
    </span>
  );
}

/** Valor da definição que é imagem (URL ou data URI), e não um nome. */
const ehImagem = (s: string) => s.startsWith('data:') || s.includes('/');

/**
 * Ícone de um tipo de widget na biblioteca, nesta ordem: o do hospedeiro (`widget:<tipo>`), o da definição
 * do widget quando é imagem (widgets do hospedeiro trazem o próprio), o do pacote por tipo e, sem nenhum,
 * as iniciais do tipo.
 */
export function useIconeDoWidget(tipo: string, iconeDaDefinicao: string | undefined, tamanho: number): ReactNode {
  const { icons } = useArchBoard();
  const padrao = iconeDaDefinicao && ehImagem(iconeDaDefinicao) ? iconeDaDefinicao : WIDGET_ICONS[tipo];
  if (icons[`widget:${tipo}`] === undefined && !padrao) {
    return (
      <span aria-hidden style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center', width: tamanho, height: tamanho,
        borderRadius: 6, background: 'var(--mantine-color-default-hover)', fontSize: tamanho * 0.36, fontWeight: 600 }}>
        {tipo.slice(0, 2).toUpperCase()}
      </span>
    );
  }
  return desenhar(icons[`widget:${tipo}`], padrao!, tamanho);
}
