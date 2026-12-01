// Datasets do protótipo (prototype/fixtures.json) no formato de GET /datasets, para as páginas de teste.
import fixtures from '../../../prototype/fixtures.json';

const papel: Record<string, string> = { medida: 'measure', 'dimensão': 'dimension', tempo: 'time' };
export const datasetsDoPrototipo = fixtures.datasets.map((d) => {
  const params = d.params.map((p) => {
    const [, name, type, req] = /^(\S+) \((\w+)(, obrigatório)?\)$/.exec(p)!;
    return { name: name!, type: type!, required: !!req };
  });
  const output = d.saida.map((s) => { const [field, role, unit] = s.split(' · '); return { field: field!, role: papel[role!] ?? null, unit: unit ?? null }; });
  const document = { key: d.chave, name: d.nome, type: d.tipo, connection: d.tipo === 'sql' ? 'erp-leitura' : undefined,
    scope: { tenant: 'required', user: 'by-attribute', attribute: 'vendedorId' }, params, output,
    definition: d.tipo === 'sql' ? { sql: 'select 1' } : d.tipo === 'provider' ? { provider: d.chave } : {}, cache: { ttlSeconds: d.cache === '15 min' ? 900 : 300 }, limits: { maxRows: 500, timeoutSeconds: 10 } };
  return { key: d.chave, name: d.nome, type: d.tipo, origin: 'TENANT', tenantRule: 'required', byAttribute: true, attribute: 'vendedorId', params, output, document };
});
