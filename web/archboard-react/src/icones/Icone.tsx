// Ícone da barra do editor e das telas (docs/marca/icones). Decorativo: o botão já tem o texto, então a
// imagem fica fora da árvore de acessibilidade. Em botão cheio (cor primária), o ícone azul ganha um fundo
// claro para não se perder.
export function Icone({ src, tamanho = 18, sobreCor = false }: { src: string; tamanho?: number; sobreCor?: boolean }) {
  const img = <img src={src} alt="" aria-hidden width={tamanho} height={tamanho} draggable={false} style={{ display: 'block' }} />;
  if (!sobreCor) return img;
  return <span aria-hidden style={{ display: 'inline-flex', background: '#fff', borderRadius: 4, padding: 1 }}>{img}</span>;
}
