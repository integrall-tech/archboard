import { describe, expect, it } from 'vitest';
import { lerFragmento } from './fragmento';

describe('fragmento da incorporação', () => {
  it('token e publicação; sem um dos dois, nada', () => {
    expect(lerFragmento('#t=abc.def.ghi&r=r1')).toEqual({ token: 'abc.def.ghi', releaseId: 'r1' });
    expect(lerFragmento('#t=abc')).toBeNull();
    expect(lerFragmento('')).toBeNull();
  });
});
