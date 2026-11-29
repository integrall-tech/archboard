// Gera os tipos TypeScript do painel a partir do esquema canônico (ADR-013, ADR-016).
// A saída vai para generated/ts e entra no repositório; o CI regenera e falha se houver diferença.
// O json-schema-to-typescript é ferramenta só de build (ADR-018).
import { compile } from 'json-schema-to-typescript';
import { readdir, readFile, writeFile, mkdir } from 'node:fs/promises';
import { join, basename } from 'node:path';

const ORIGEM = 'painel';
const DESTINO = join('generated', 'ts');

// Palavras-chave que só o gerador Java entende; o gerador TS não precisa delas.
const SO_JAVA = new Set(['javaType', 'existingJavaType']);

const semChavesJava = (no) => {
  if (Array.isArray(no)) return no.map(semChavesJava);
  if (no && typeof no === 'object') {
    return Object.fromEntries(
      Object.entries(no).filter(([k]) => !SO_JAVA.has(k)).map(([k, v]) => [k, semChavesJava(v)]),
    );
  }
  return no;
};

const banner = (arquivo) => `/*
 * Gerado de schema/${ORIGEM}/${arquivo} por schema/gerar-tipos.mjs. Não edite à mão:
 * altere o esquema e rode "npm run gerar" em schema/.
 */`;

await mkdir(DESTINO, { recursive: true });
const arquivos = (await readdir(ORIGEM)).filter((n) => n.endsWith('.schema.json')).sort();
if (arquivos.length === 0) throw new Error(`nenhum esquema em ${ORIGEM}`);

for (const arquivo of arquivos) {
  const esquema = semChavesJava(JSON.parse(await readFile(join(ORIGEM, arquivo), 'utf8')));
  // O título é para pessoas; o nome do tipo raiz é o mesmo da classe Java gerada.
  esquema.title = "Dashboard";
  const ts = await compile(esquema, 'Dashboard', {
    bannerComment: banner(arquivo),
    additionalProperties: true,
    unreachableDefinitions: false,
    format: true,
    declareExternallyReferenced: true,
    strictIndexSignatures: false,
  });
  const saida = join(DESTINO, basename(arquivo, '.schema.json') + '.d.ts');
  await writeFile(saida, ts);
  console.log(`gerado ${saida}`);
}
