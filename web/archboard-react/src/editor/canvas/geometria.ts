// Geometria do motor de canvas livre (add-free-canvas, grupo 2; RFC-003, seção 5.2). Funções puras sobre
// posições em pixels da tela: o palco interativo só traduz ponteiro e teclado para elas. Tudo em
// coordenadas da tela (antes do zoom), com rotação em graus em torno do centro do widget.

/** Posição de canvas de um widget (esquema: `x`, `y`, `w`, `h`, `rotation`, `z`). */
export interface Caixa {
  x: number;
  y: number;
  w: number;
  h: number;
  rotation?: number;
  z?: number;
}

/** Retângulo alinhado aos eixos. */
export interface Retangulo {
  x: number;
  y: number;
  w: number;
  h: number;
}

const rad = (g: number) => (g * Math.PI) / 180;

/** Gira um vetor pelo ângulo em graus. */
export function girarVetor(vx: number, vy: number, graus: number): [number, number] {
  const c = Math.cos(rad(graus));
  const s = Math.sin(rad(graus));
  return [vx * c - vy * s, vx * s + vy * c];
}

/** Retângulo que envolve a caixa girada: é por ele que o widget girado encaixa (RFC-003, seção 5.2). */
export function envolvente(c: Caixa): Retangulo {
  const r = c.rotation ?? 0;
  if (r % 360 === 0) return { x: c.x, y: c.y, w: c.w, h: c.h };
  const cx = c.x + c.w / 2;
  const cy = c.y + c.h / 2;
  const cos = Math.abs(Math.cos(rad(r)));
  const sin = Math.abs(Math.sin(rad(r)));
  const w = c.w * cos + c.h * sin;
  const h = c.w * sin + c.h * cos;
  return { x: cx - w / 2, y: cy - h / 2, w, h };
}

/** Retângulo que envolve todos. */
export function uniao(rs: readonly Retangulo[]): Retangulo {
  const x = Math.min(...rs.map((r) => r.x));
  const y = Math.min(...rs.map((r) => r.y));
  const x2 = Math.max(...rs.map((r) => r.x + r.w));
  const y2 = Math.max(...rs.map((r) => r.y + r.h));
  return { x, y, w: x2 - x, h: y2 - y };
}

/** Se dois retângulos se tocam (seleção por área: o que a área encosta entra). */
export function intersecta(a: Retangulo, b: Retangulo): boolean {
  return a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;
}

// ---------------------------------------------------------------------------------------------------
// Encaixe e guias

/** Guia desenhada no palco: uma linha vertical (`x`) ou horizontal (`y`), ou a marca de espaçamento igual. */
export interface Guia {
  eixo: 'x' | 'y';
  /** Posição da linha no eixo. */
  pos: number;
  /** Extensão da linha no outro eixo. */
  de: number;
  ate: number;
  tipo: 'borda' | 'centro' | 'espaco';
}

export interface Encaixe {
  dx: number;
  dy: number;
  guias: Guia[];
}

interface Candidato { delta: number; guia: Guia }

const pontos = (inicio: number, tamanho: number) => [inicio, inicio + tamanho / 2, inicio + tamanho];

/**
 * Encaixe do retângulo em movimento nas bordas e centros dos outros e da tela, e em espaçamentos iguais aos
 * que já existem entre os outros. Devolve o deslocamento a somar (no máximo `distancia` em cada eixo) e as
 * guias a desenhar. Sem candidato dentro da distância, deslocamento zero e nenhuma guia.
 */
export function encaixar(movendo: Retangulo, outros: readonly Retangulo[], tela: { w: number; h: number }, distancia: number): Encaixe {
  const alvos = [...outros, { x: 0, y: 0, w: tela.w, h: tela.h }];
  const melhor = (eixo: 'x' | 'y'): Candidato[] => {
    const ini = eixo === 'x' ? movendo.x : movendo.y;
    const tam = eixo === 'x' ? movendo.w : movendo.h;
    const meus = pontos(ini, tam);
    const candidatos: Candidato[] = [];
    for (const alvo of alvos) {
      const aIni = eixo === 'x' ? alvo.x : alvo.y;
      const aTam = eixo === 'x' ? alvo.w : alvo.h;
      const deles = pontos(aIni, aTam);
      // Extensão da guia no outro eixo: dos dois retângulos.
      const oIni = Math.min(eixo === 'x' ? movendo.y : movendo.x, eixo === 'x' ? alvo.y : alvo.x);
      const oFim = Math.max(eixo === 'x' ? movendo.y + movendo.h : movendo.x + movendo.w, eixo === 'x' ? alvo.y + alvo.h : alvo.x + alvo.w);
      meus.forEach((m, i) => deles.forEach((d, j) => {
        const delta = d - m;
        if (Math.abs(delta) <= distancia) {
          candidatos.push({ delta, guia: { eixo, pos: d, de: oIni, ate: oFim, tipo: i === 1 && j === 1 ? 'centro' : 'borda' } });
        }
      }));
    }
    candidatos.push(...espacos(eixo, movendo, outros, distancia));
    if (candidatos.length === 0) return [];
    const menor = Math.min(...candidatos.map((c) => Math.abs(c.delta)));
    // Todas as guias do mesmo deslocamento aparecem juntas (ex.: borda e centro coincidentes).
    const escolhido = candidatos.find((c) => Math.abs(c.delta) === menor)!.delta;
    return candidatos.filter((c) => c.delta === escolhido);
  };
  const cx = melhor('x');
  const cy = melhor('y');
  return { dx: cx[0]?.delta ?? 0, dy: cy[0]?.delta ?? 0, guias: [...cx, ...cy].map((c) => c.guia) };
}

/** Espaçamento igual: o vão entre dois vizinhos alinhados vira candidato ao lado de qualquer outro. */
function espacos(eixo: 'x' | 'y', movendo: Retangulo, outros: readonly Retangulo[], distancia: number): Candidato[] {
  const ini = (r: Retangulo) => (eixo === 'x' ? r.x : r.y);
  const fim = (r: Retangulo) => (eixo === 'x' ? r.x + r.w : r.y + r.h);
  const sobrepoe = (a: Retangulo, b: Retangulo) => (eixo === 'x'
    ? a.y < b.y + b.h && b.y < a.y + a.h
    : a.x < b.x + b.w && b.x < a.x + a.w);
  const vaos: number[] = [];
  for (const a of outros) {
    for (const b of outros) {
      if (a === b || !sobrepoe(a, b)) continue;
      const vao = ini(b) - fim(a);
      if (vao > 0) vaos.push(vao);
    }
  }
  const out: Candidato[] = [];
  for (const outro of outros) {
    if (!sobrepoe(outro, movendo)) continue;
    for (const vao of vaos) {
      // À direita (ou abaixo) do outro, com o mesmo vão; e à esquerda (ou acima).
      for (const delta of [fim(outro) + vao - ini(movendo), ini(outro) - vao - fim(movendo)]) {
        if (Math.abs(delta) <= distancia) {
          const pos = delta === fim(outro) + vao - ini(movendo) ? fim(outro) + vao / 2 : ini(outro) - vao / 2;
          out.push({ delta, guia: { eixo, pos, de: eixo === 'x' ? movendo.y : movendo.x, ate: eixo === 'x' ? movendo.y + movendo.h : movendo.x + movendo.w, tipo: 'espaco' } });
        }
      }
    }
  }
  return out;
}

// ---------------------------------------------------------------------------------------------------
// Redimensionar e girar

/** Alça de redimensionar: direção em cada eixo (-1 início, 1 fim, 0 sem mudança). */
export interface Alca { sx: -1 | 0 | 1; sy: -1 | 0 | 1 }

export const ALCAS: Readonly<Record<string, Alca>> = {
  nw: { sx: -1, sy: -1 }, n: { sx: 0, sy: -1 }, ne: { sx: 1, sy: -1 }, e: { sx: 1, sy: 0 },
  se: { sx: 1, sy: 1 }, s: { sx: 0, sy: 1 }, sw: { sx: -1, sy: 1 }, w: { sx: -1, sy: 0 },
};

/**
 * Redimensiona puxando uma alça, com o ponto oposto parado na tela, inclusive em widget girado. `dx` e `dy`
 * são o deslocamento do ponteiro na tela. Com `proporcional` (Shift), numa alça de canto, mantém a proporção.
 */
export function redimensionar(c: Caixa, alca: Alca, dx: number, dy: number,
  opcoes: { proporcional?: boolean; minW?: number; minH?: number } = {}): Caixa {
  const r = c.rotation ?? 0;
  const [ldx, ldy] = girarVetor(dx, dy, -r);
  let w = c.w + alca.sx * ldx;
  let h = c.h + alca.sy * ldy;
  if (opcoes.proporcional && alca.sx !== 0 && alca.sy !== 0) {
    const k = Math.max(w / c.w, h / c.h);
    w = c.w * k;
    h = c.h * k;
  }
  w = Math.max(opcoes.minW ?? 1, w);
  h = Math.max(opcoes.minH ?? 1, h);
  // O ponto oposto à alça fica onde estava.
  const cx = c.x + c.w / 2;
  const cy = c.y + c.h / 2;
  const [ax, ay] = girarVetor((-alca.sx * c.w) / 2, (-alca.sy * c.h) / 2, r);
  const ancoraX = cx + ax;
  const ancoraY = cy + ay;
  const [bx, by] = girarVetor((-alca.sx * w) / 2, (-alca.sy * h) / 2, r);
  const ncx = ancoraX - bx;
  const ncy = ancoraY - by;
  return { ...c, x: Math.round(ncx - w / 2), y: Math.round(ncy - h / 2), w: Math.round(w), h: Math.round(h) };
}

/** Passo de rotação com Shift (RFC-003, seção 5.2). */
export const PASSO_ROTACAO = 15;

/** Ângulo para o ponteiro em (px, py), com a alça de girar acima do widget; com `passo`, arredonda. */
export function girar(c: Caixa, px: number, py: number, passo = false): number {
  const cx = c.x + c.w / 2;
  const cy = c.y + c.h / 2;
  let g = (Math.atan2(py - cy, px - cx) * 180) / Math.PI + 90;
  if (passo) g = Math.round(g / PASSO_ROTACAO) * PASSO_ROTACAO;
  return normalizarAngulo(Math.round(g * 10) / 10);
}

/** Ângulo em (-180, 180]. */
export function normalizarAngulo(g: number): number {
  let a = ((g % 360) + 360) % 360;
  if (a > 180) a -= 360;
  return a === -0 ? 0 : a;
}

// ---------------------------------------------------------------------------------------------------
// Alinhar e distribuir

export type Alinhamento = 'left' | 'hcenter' | 'right' | 'top' | 'vcenter' | 'bottom';

/**
 * Alinha os widgets pelo retângulo da seleção (ou pela tela, com um só). Devolve o novo `x`/`y` de cada um,
 * movendo pelo retângulo envolvente, para que widgets girados alinhem pelo que se vê.
 */
export function alinhar(caixas: ReadonlyMap<string, Caixa>, modo: Alinhamento, tela: { w: number; h: number }): Map<string, Caixa> {
  const envs = new Map([...caixas].map(([id, c]) => [id, envolvente(c)]));
  const ref = caixas.size === 1 ? { x: 0, y: 0, w: tela.w, h: tela.h } : uniao([...envs.values()]);
  const out = new Map<string, Caixa>();
  for (const [id, c] of caixas) {
    const e = envs.get(id)!;
    let dx = 0;
    let dy = 0;
    if (modo === 'left') dx = ref.x - e.x;
    if (modo === 'hcenter') dx = ref.x + ref.w / 2 - (e.x + e.w / 2);
    if (modo === 'right') dx = ref.x + ref.w - (e.x + e.w);
    if (modo === 'top') dy = ref.y - e.y;
    if (modo === 'vcenter') dy = ref.y + ref.h / 2 - (e.y + e.h / 2);
    if (modo === 'bottom') dy = ref.y + ref.h - (e.y + e.h);
    out.set(id, { ...c, x: Math.round(c.x + dx), y: Math.round(c.y + dy) });
  }
  return out;
}

/** Distribui com vãos iguais na horizontal ou na vertical; o primeiro e o último ficam. Precisa de 3 ou mais. */
export function distribuir(caixas: ReadonlyMap<string, Caixa>, eixo: 'h' | 'v'): Map<string, Caixa> {
  const out = new Map(caixas);
  if (caixas.size < 3) return out;
  const ordem = [...caixas].map(([id, c]) => ({ id, c, e: envolvente(c) }))
    .sort((a, b) => (eixo === 'h' ? a.e.x - b.e.x : a.e.y - b.e.y));
  const ini = (e: Retangulo) => (eixo === 'h' ? e.x : e.y);
  const tam = (e: Retangulo) => (eixo === 'h' ? e.w : e.h);
  const total = ini(ordem.at(-1)!.e) + tam(ordem.at(-1)!.e) - ini(ordem[0]!.e);
  const ocupado = ordem.reduce((s, o) => s + tam(o.e), 0);
  const vao = (total - ocupado) / (ordem.length - 1);
  let cursor = ini(ordem[0]!.e);
  for (const o of ordem) {
    const delta = cursor - ini(o.e);
    out.set(o.id, eixo === 'h' ? { ...o.c, x: Math.round(o.c.x + delta) } : { ...o.c, y: Math.round(o.c.y + delta) });
    cursor += tam(o.e) + vao;
  }
  return out;
}

// ---------------------------------------------------------------------------------------------------
// Grupos (ADR-022, item 7)

/**
 * Agrupar: o grupo é o retângulo que envolve os selecionados; cada um passa a ter posição relativa ao canto
 * do grupo, com a mesma rotação.
 */
export function agrupar(caixas: ReadonlyMap<string, Caixa>): { grupo: Caixa; filhos: Map<string, Caixa> } {
  const caixaGrupo = uniao([...caixas.values()].map(envolvente));
  const g = { x: Math.round(caixaGrupo.x), y: Math.round(caixaGrupo.y), w: Math.round(caixaGrupo.w), h: Math.round(caixaGrupo.h) };
  const filhos = new Map([...caixas].map(([id, c]) => [id, { ...c, x: c.x - g.x, y: c.y - g.y }]));
  return { grupo: { ...g, rotation: 0 }, filhos };
}

/**
 * Desagrupar: os filhos voltam a posições absolutas na tela. Se o grupo está girado, a rotação dele é
 * incorporada: o centro do filho gira em torno do centro do grupo, e o ângulo do grupo soma ao do filho.
 */
export function desagrupar(grupo: Caixa, filhos: ReadonlyMap<string, Caixa>): Map<string, Caixa> {
  const r = grupo.rotation ?? 0;
  const gcx = grupo.x + grupo.w / 2;
  const gcy = grupo.y + grupo.h / 2;
  const out = new Map<string, Caixa>();
  for (const [id, c] of filhos) {
    // Centro do filho em relação ao centro do grupo, girado pelo ângulo do grupo.
    const [vx, vy] = girarVetor(c.x + c.w / 2 - grupo.w / 2, c.y + c.h / 2 - grupo.h / 2, r);
    const cx = gcx + vx;
    const cy = gcy + vy;
    out.set(id, { ...c, x: Math.round(cx - c.w / 2), y: Math.round(cy - c.h / 2), rotation: normalizarAngulo((c.rotation ?? 0) + r) });
  }
  return out;
}

// ---------------------------------------------------------------------------------------------------
// Ordem de empilhamento

export type Ordem = 'frente' | 'tras' | 'topo' | 'fundo';

/**
 * Nova camada (`z`) dos irmãos depois de mover os selecionados: uma posição para a frente ou para trás, ou
 * até o topo ou o fundo. Os `z` são renumerados de 1 em diante, na ordem resultante.
 */
export function reordenar(irmaos: ReadonlyArray<{ id: string; z: number }>, selecionados: ReadonlySet<string>, ordem: Ordem): Map<string, number> {
  const lista = [...irmaos].sort((a, b) => a.z - b.z || (a.id < b.id ? -1 : 1)).map((i) => i.id);
  if (ordem === 'topo' || ordem === 'fundo') {
    const fixos = lista.filter((id) => !selecionados.has(id));
    const movidos = lista.filter((id) => selecionados.has(id));
    const nova = ordem === 'topo' ? [...fixos, ...movidos] : [...movidos, ...fixos];
    return new Map(nova.map((id, i) => [id, i + 1]));
  }
  const nova = [...lista];
  if (ordem === 'frente') {
    for (let i = nova.length - 2; i >= 0; i--) {
      if (selecionados.has(nova[i]!) && !selecionados.has(nova[i + 1]!)) [nova[i], nova[i + 1]] = [nova[i + 1]!, nova[i]!];
    }
  } else {
    for (let i = 1; i < nova.length; i++) {
      if (selecionados.has(nova[i]!) && !selecionados.has(nova[i - 1]!)) [nova[i], nova[i - 1]] = [nova[i - 1]!, nova[i]!];
    }
  }
  return new Map(nova.map((id, i) => [id, i + 1]));
}
