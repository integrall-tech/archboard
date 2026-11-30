// Chave de uma chamada de dados: dataset mais parâmetros em JSON canônico (chaves ordenadas), para que
// widgets com os mesmos parâmetros em ordem diferente compartilhem a chamada (tarefa 3.3).
function canonical(v: unknown): unknown {
  if (Array.isArray(v)) return v.map(canonical);
  if (v !== null && typeof v === 'object') {
    return Object.fromEntries(Object.keys(v).sort().map((k) => [k, canonical((v as Record<string, unknown>)[k])]));
  }
  return v;
}

export function callKey(dataset: string, params: Readonly<Record<string, unknown>>): string {
  return `${dataset}\u0000${JSON.stringify(canonical(params))}`;
}
