// Exportar o painel como imagem PNG (tarefa 7.5; spec designer, "Exportar como imagem"; ADR-010:
// `html-to-image`). A imagem é o painel como está na tela, com os filtros aplicados; o que tem
// `data-export-ignore` (botões da própria barra) e as alças de redimensionar do editor ficam de fora.
import { toPng } from 'html-to-image';

/** Atributo que tira um elemento da imagem. */
export const EXPORT_IGNORE = 'data-export-ignore';

/** Nome do arquivo: o do painel, sem caracteres de caminho, com a data. */
export function exportFileName(name: string, now: Date): string {
  const base = name.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase()
    .replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '') || 'painel';
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${base}-${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}.png`;
}

/** O que entra na imagem. */
export function includeInExport(node: Node): boolean {
  if (!(node instanceof Element)) return true;
  return !node.hasAttribute(EXPORT_IGNORE) && !node.classList.contains('react-resizable-handle');
}

/** Gera o PNG do elemento e entrega o download ao navegador. */
export async function exportPng(node: HTMLElement, options: { name: string; background: string; now?: Date }): Promise<void> {
  const url = await toPng(node, { backgroundColor: options.background, pixelRatio: 2, cacheBust: true, filter: includeInExport });
  const a = document.createElement('a');
  a.href = url;
  a.download = exportFileName(options.name, options.now ?? new Date());
  document.body.appendChild(a);
  a.click();
  a.remove();
}
