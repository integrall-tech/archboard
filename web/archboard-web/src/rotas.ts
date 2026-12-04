// Rotas da aplicação por fragmento (#/paineis, #/editor/<id>...): a API e os arquivos ficam no mesmo servidor, e o
// fragmento não vai ao servidor nem aos logs.
export type Rota =
  | { tela: 'paineis' }
  | { tela: 'editor'; id: string }
  | { tela: 'publicacao'; id: string }
  | { tela: 'templates' }
  | { tela: 'datasets' }
  | { tela: 'parametros' }
  | { tela: 'usuarios' };

export const TELAS_DO_MENU = ['paineis', 'templates', 'datasets', 'parametros', 'usuarios'] as const;

export function lerRota(hash: string): Rota {
  const partes = hash.replace(/^#\/?/, '').split('/').filter(Boolean).map(decodeURIComponent);
  const [tela, id] = partes;
  if ((tela === 'editor' || tela === 'publicacao') && id) return { tela, id };
  if (tela === 'templates' || tela === 'datasets' || tela === 'parametros' || tela === 'usuarios') return { tela };
  return { tela: 'paineis' };
}

export function hrefDe(rota: Rota): string {
  return 'id' in rota ? `#/${rota.tela}/${encodeURIComponent(rota.id)}` : `#/${rota.tela}`;
}
