// Confere e grava o recorte de UF do IBGE (ADR-021). Uso:
//   curl -o uf.json "https://servicodados.ibge.gov.br/api/v4/malhas/paises/BR?intrarregiao=UF&qualidade=minima&formato=application/vnd.geo%2Bjson"
//   node scripts/gerar-mapa-uf.mjs uf.json
// A geometria não é alterada: só se confere a estrutura e se grava em JSON compacto.
import { readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const CODES = ['11', '12', '13', '14', '15', '16', '17', '21', '22', '23', '24', '25', '26', '27', '28', '29',
  '31', '32', '33', '35', '41', '42', '43', '50', '51', '52', '53'];

const origem = process.argv[2];
if (!origem) { console.error('informe o arquivo GeoJSON baixado da API de malhas do IBGE'); process.exit(2); }
const fc = JSON.parse(readFileSync(origem, 'utf8'));
const falhas = [];
if (fc.type !== 'FeatureCollection' || !Array.isArray(fc.features)) falhas.push('não é FeatureCollection');
const codes = (fc.features ?? []).map((f) => f?.properties?.codarea).sort();
if (JSON.stringify(codes) !== JSON.stringify(CODES)) falhas.push(`códigos de UF inesperados: ${codes.join(',')}`);
for (const f of fc.features ?? []) {
  if (!['Polygon', 'MultiPolygon'].includes(f?.geometry?.type)) falhas.push(`geometria inesperada em ${f?.properties?.codarea}`);
}
if (falhas.length) { console.error(falhas.join('\n')); process.exit(1); }
const destino = fileURLToPath(new URL('../src/widgets/mapa/br-uf.json', import.meta.url));
const saida = { type: 'FeatureCollection', features: fc.features.map((f) => ({ type: 'Feature', properties: { codarea: f.properties.codarea }, geometry: f.geometry })) };
writeFileSync(destino, JSON.stringify(saida));
console.log(`${saida.features.length} UFs gravadas em ${destino}`);
