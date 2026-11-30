// Tema resolvido do painel (RFC-003, seção 6). Aqui só o esquema; paletas e os temas de VChart e
// VTable derivados do Mantine vêm no grupo 4 do pacote add-viewer-and-widgets.
import type { ResolvedTheme } from '../contrato/widget';
import type { DashboardTheme } from '../modelo';

export function resolveScheme(theme: DashboardTheme | undefined, hostScheme: 'light' | 'dark'): 'light' | 'dark' {
  const s = theme?.scheme;
  return s === 'light' || s === 'dark' ? s : hostScheme;
}

export function resolveTheme(theme: DashboardTheme | undefined, hostScheme: 'light' | 'dark'): ResolvedTheme {
  return { scheme: resolveScheme(theme, hostScheme), palette: [], chart: {}, table: {} };
}
