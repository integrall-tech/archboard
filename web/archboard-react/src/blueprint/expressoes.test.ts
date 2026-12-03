// Suíte de conformidade da linguagem de expressões no interpretador TypeScript (ADR-008; tarefa 1.5).
// O interpretador Java do núcleo roda o mesmo arquivo: um resultado diferente falha o CI.
import { describe, expect, it } from 'vitest';
import suite from '../../../../schema/expressoes/conformidade.json';
import { compilar, ErroDeExpressao, LIMITES_PADRAO, numeroEmTexto, validar, type Limites, type Valor } from './expressoes';

interface Caso {
  nome: string;
  expr: string;
  valor: Valor;
  variaveis: Record<string, Valor>;
  resultado?: Valor;
  erro?: { tipo: string; motivo: string };
  limites?: Partial<{ profundidade: number; operacoes: number; lista: number }>;
}

const limitesDe = (c: Caso): Limites => ({ ...LIMITES_PADRAO, ...suite.limites, ...(c.limites ?? {}) });

describe('suíte de conformidade', () => {
  for (const c of suite.casos as Caso[]) {
    it(c.nome, () => {
      let obtido: { resultado: Valor } | { erro: { tipo: string; motivo: string } };
      try {
        obtido = { resultado: compilar(c.expr, limitesDe(c)).avaliar({ valor: c.valor, variaveis: c.variaveis }) };
      } catch (e) {
        if (!(e instanceof ErroDeExpressao)) throw e;
        obtido = { erro: { tipo: e.tipo, motivo: e.motivo } };
      }
      expect(obtido).toEqual(c.erro ? { erro: c.erro } : { resultado: c.resultado });
    });
  }
});

describe('além da suíte', () => {
  it('validar devolve o erro sem lançar; expressão válida é null', () => {
    expect(validar('valor.total > 1')).toBeNull();
    expect(validar('window.x')).toMatchObject({ tipo: 'validacao', motivo: 'nome-desconhecido' });
  });

  it('hoje e agora no formato da referência', () => {
    const e = compilar('hoje()').avaliar({ valor: null, variaveis: {} });
    expect(e).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(compilar('agora()').avaliar({ valor: null, variaveis: {} })).toMatch(/^\d{4}-\d{2}-\d{2}T/);
  });

  it('número em texto sem notação exponencial', () => {
    expect(numeroEmTexto(1.5e-7)).toBe('0.00000015');
    expect(numeroEmTexto(1e21)).toBe('1000000000000000000000');
    expect(numeroEmTexto(-0)).toBe('0');
  });

  it('nem eval nem Function no interpretador', async () => {
    const { readFileSync } = await import('node:fs');
    const { resolve } = await import('node:path');
    const fonte = readFileSync(resolve(process.cwd(), 'src/blueprint/expressoes.ts'), 'utf8');
    expect(fonte).not.toMatch(/\beval\s*\(|new Function|Function\(/);
  });
});
