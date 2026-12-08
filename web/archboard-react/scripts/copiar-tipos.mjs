// Copia os tipos do painel gerados do esquema canônico (schema/generated/ts, ADR-016) para dentro do
// pacote, como .ts, para que entrem no build e nas declarações publicadas. A fonte continua sendo o
// esquema: a cópia não vai para o repositório. Copia também a lista de tipos com versão nativa no Flutter
// (schema/plataformas/flutter.json, tarefa 6.1 do add-flutter-renderer).
import { readdir, readFile, writeFile, mkdir } from 'node:fs/promises';
import { join, dirname, basename } from 'node:path';
import { fileURLToPath } from 'node:url';

const aqui = dirname(fileURLToPath(import.meta.url));
const origem = join(aqui, '..', '..', '..', 'schema', 'generated', 'ts');
const destino = join(aqui, '..', 'src', 'modelo', 'gerado');

await mkdir(destino, { recursive: true });
const arquivos = (await readdir(origem)).filter((n) => n.endsWith('.d.ts'));
if (arquivos.length === 0) throw new Error(`nenhum tipo gerado em ${origem}`);
for (const arquivo of arquivos) {
  const texto = await readFile(join(origem, arquivo), 'utf8');
  await writeFile(join(destino, basename(arquivo, '.d.ts') + '.ts'), texto);
}

const plataformas = join(aqui, '..', '..', '..', 'schema', 'plataformas', 'flutter.json');
await writeFile(join(destino, 'plataformas-flutter.json'), await readFile(plataformas, 'utf8'));
