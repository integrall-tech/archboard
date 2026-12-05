#!/usr/bin/env node
// Confere as licenças das dependências npm.
//
//   node scripts/verificar-licencas-npm.mjs <pasta node_modules>
//     Toda a árvore instalada: ferramentas de build e de teste (ADR-017, ADR-018).
//
//   node scripts/verificar-licencas-npm.mjs --producao <pasta do pacote>
//     Só o que vai para o hospedeiro: dependências e dependências de par do pacote, com as transitivas.
//     Aceita só MIT, ISC, Apache-2.0 e BSD (ADR-010; ISC pelo adendo ao ADR-017) e exige o arquivo de licença no pacote instalado.
//
// Falha se algum pacote não declara licença ou declara licença fora da lista. Em expressão SPDX com
// OR, basta uma opção permitida; com AND, todas precisam ser.
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { join, dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

// Pacotes sem arquivo de licença no tarball, com o LICENSE conferido na origem (versão exata).
const CONFERIDAS = JSON.parse(readFileSync(join(dirname(fileURLToPath(import.meta.url)), 'licencas-npm-conferidas.json'), 'utf8'));

// ADR-010: o que chega ao hospedeiro; ISC pelo adendo ao ADR-017.
const PRODUCAO = new Set(['MIT', 'MIT-0', 'Apache-2.0', 'BSD-2-Clause', 'BSD-3-Clause', '0BSD', 'ISC']);

const PERMITIDAS = new Set([
  // ADR-010 e adendos ao ADR-017 (MIT-0, ISC)
  'MIT', 'MIT-0', 'Apache-2.0', 'BSD-2-Clause', 'BSD-3-Clause', '0BSD', 'ISC',
  // Adendo de 04/12/2026 ao ADR-018 (site de documentação, ADR-029): domínio público e permissivas
  'CC0-1.0', 'Unlicense', 'BlueOak-1.0.0',
  // ... dados de navegadores só no build (caniuse-lite) e a busca do site (lunr-languages), sem modificação
  'CC-BY-4.0', 'MPL-1.1',
  // ADR-018, permissivas
  'Python-2.0', 'PSF-2.0',
  // ADR-018, copyleft fraco, só no build
  'CDDL-1.0', 'CDDL-1.1', 'EPL-1.0', 'EPL-2.0', 'MPL-2.0', 'LGPL-2.1', 'LGPL-2.1-only', 'LGPL-2.1-or-later',
  'LGPL-3.0', 'LGPL-3.0-only', 'LGPL-3.0-or-later',
]);


const licencaDe = (pkg) => {
  if (typeof pkg.license === 'string') return pkg.license;
  if (pkg.license && typeof pkg.license.type === 'string') return pkg.license.type;
  if (Array.isArray(pkg.licenses)) return pkg.licenses.map((l) => l.type ?? l).join(' OR ');
  return null;
};

const aceita = (expressao, permitidas = PERMITIDAS) => {
  const limpa = expressao.replace(/[()]/g, ' ').trim();
  return limpa.split(/\s+OR\s+/).some((alternativa) =>
    alternativa.split(/\s+AND\s+/).every((termo) => permitidas.has(termo.trim())));
};

function verificarProducao(dir) {
  if (!dir || !existsSync(join(dir, 'node_modules'))) {
    console.error('informe a pasta do pacote, com node_modules; rode "npm ci" antes');
    process.exit(2);
  }
  const raiz = JSON.parse(readFileSync(join(dir, 'package.json'), 'utf8'));
  // Resolve cada dependência como o Node: primeiro em node_modules da pasta do pacote, depois subindo
  // até a raiz. Assim uma versão aninhada (ex.: tslib dentro do echarts) também é conferida.
  const raizAbs = resolve(dir);
  const localizar = (de, nome) => {
    for (let atual = de; ; atual = dirname(atual)) {
      const candidato = join(atual, 'node_modules', nome);
      if (existsSync(join(candidato, 'package.json'))) return candidato;
      if (atual === raizAbs || !atual.startsWith(raizAbs)) return null;
    }
  };
  // Dependências e dependências de par chegam ao hospedeiro, com as transitivas.
  const iniciais = [...Object.keys(raiz.dependencies ?? {}), ...Object.keys(raiz.peerDependencies ?? {})];
  const fila = iniciais.map((n) => localizar(raizAbs, n)).filter(Boolean);
  const visitados = new Set();
  const problemas = [];
  const vistos = [];
  while (fila.length > 0) {
    const pastaPacote = fila.shift();
    if (visitados.has(pastaPacote)) continue;
    visitados.add(pastaPacote);
    const pkg = JSON.parse(readFileSync(join(pastaPacote, 'package.json'), 'utf8'));
    for (const d of Object.keys(pkg.dependencies ?? {})) {
      const achado = localizar(pastaPacote, d);
      if (achado) fila.push(achado);
      else if (!(pkg.optionalDependencies ?? {})[d]) problemas.push(`${pkg.name}@${pkg.version}: dependência ${d} não instalada`);
    }
    const licenca = licencaDe(pkg);
    const arquivo = readdirSync(pastaPacote).find((n) => /^(license|licence|copying)/i.test(n));
    vistos.push(`${pkg.name}@${pkg.version}`);
    if (!licenca || !aceita(licenca, PRODUCAO)) problemas.push(`${pkg.name}@${pkg.version}: ${licenca ?? 'sem licença declarada'}`);
    else if (!arquivo && CONFERIDAS[`${pkg.name}@${pkg.version}`]?.licenca !== licenca) {
      problemas.push(`${pkg.name}@${pkg.version}: sem arquivo de licença no pacote nem conferência em scripts/licencas-npm-conferidas.json`);
    }
  }
  if (problemas.length > 0) {
    console.error('Dependências de produção fora do ADR-010:');
    for (const p of problemas) console.error(`  - ${p}`);
    process.exit(1);
  }
  console.log(`${new Set(vistos).size} pacotes npm de produção com MIT, Apache-2.0 ou BSD e arquivo de licença (ADR-010):`);
  for (const v of [...new Set(vistos)].sort()) console.log(`  ${v}`);
}

if (process.argv[2] === '--producao') {
  verificarProducao(process.argv[3]);
  process.exit(0);
}

const pasta = process.argv[2];
if (!pasta || !existsSync(pasta)) {
  console.error('informe a pasta node_modules; rode "npm ci" antes');
  process.exit(2);
}

const pacotes = [];
const visitar = (dir) => {
  for (const nome of readdirSync(dir)) {
    if (nome.startsWith('.')) continue;
    const caminho = join(dir, nome);
    if (nome.startsWith('@')) { visitar(caminho); continue; }
    const manifesto = join(caminho, 'package.json');
    if (!existsSync(manifesto)) continue;
    const pkg = JSON.parse(readFileSync(manifesto, 'utf8'));
    const id = `${pkg.name}@${pkg.version}`;
    // Sem licença no package.json: vale a conferida à mão no arquivo do pacote ou na origem.
    pacotes.push({ id, licenca: licencaDe(pkg) ?? CONFERIDAS[id]?.licenca ?? null });
    const aninhados = join(caminho, 'node_modules');
    if (existsSync(aninhados)) visitar(aninhados);
  }
};
visitar(pasta);

const recusados = pacotes.filter((p) => !p.licenca || !aceita(p.licenca));
if (recusados.length > 0) {
  console.error('Licenças fora do ADR-018:');
  for (const p of recusados) console.error(`  - ${p.id}: ${p.licenca ?? 'sem licença declarada'}`);
  process.exit(1);
}
console.log(`${pacotes.length} pacotes npm de build com licença permitida (ADR-018).`);
