import { describe, expect, it } from 'vitest';
import { getPath, setPath } from './caminho';

describe('props por caminho', () => {
  it('lê e grava caminhos aninhados sem mutar', () => {
    const a = { title: 'x', axis: { min: 1 } };
    expect(getPath(a, 'axis.min')).toBe(1);
    expect(getPath(a, 'axis.max')).toBeUndefined();
    const b = setPath(a, 'axis.max', 9);
    expect(b).toEqual({ title: 'x', axis: { min: 1, max: 9 } });
    expect(a).toEqual({ title: 'x', axis: { min: 1 } });
  });

  it('undefined remove a chave e o objeto que ficar vazio', () => {
    expect(setPath({ axis: { min: 1 }, t: 1 }, 'axis.min', undefined)).toEqual({ t: 1 });
    expect(setPath(undefined, 'title', 'y')).toEqual({ title: 'y' });
  });
});
