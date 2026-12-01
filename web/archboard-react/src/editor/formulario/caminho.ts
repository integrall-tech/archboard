// Leitura e escrita de props por caminho ("title", "axis.min"), sem mutar o objeto.

export function getPath(obj: unknown, path: string): unknown {
  let cur: unknown = obj;
  for (const part of path.split('.')) {
    if (cur === null || typeof cur !== 'object') return undefined;
    cur = (cur as Record<string, unknown>)[part];
  }
  return cur;
}

/** Objeto novo com o valor no caminho; `undefined` remove a chave (e objetos que ficarem vazios). */
export function setPath(obj: Readonly<Record<string, unknown>> | undefined, path: string, value: unknown): Record<string, unknown> {
  const [head, ...rest] = path.split('.');
  const base: Record<string, unknown> = { ...(obj ?? {}) };
  if (rest.length === 0) {
    if (value === undefined) delete base[head!]; else base[head!] = value;
    return base;
  }
  const child = base[head!];
  const next = setPath(child && typeof child === 'object' ? (child as Record<string, unknown>) : {}, rest.join('.'), value);
  if (Object.keys(next).length === 0) delete base[head!]; else base[head!] = next;
  return base;
}
