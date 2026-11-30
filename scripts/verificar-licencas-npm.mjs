#!/usr/bin/env node
// Confere as licenças das dependências npm.
//
//   node scripts/verificar-licencas-npm.mjs <pasta node_modules>
//     Toda a árvore instalada: ferramentas de build e de teste (ADR-017, ADR-018).
//
//   node scripts/verificar-licencas-npm.mjs --producao <pasta do pacote>
//     Só o que vai para o hospedeiro: dependências e dependências de par do pacote, com as transitivas.
//     Aceita só MIT, Apache-2.0 e BSD (ADR-010) e exige o arquivo de licença no pacote instalado.
//
// Falha se algum pacote não declara licença ou declara licença fora da lista. Em expressão SPDX com
// OR, basta uma opção permitida; com AND, todas precisam ser.
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { execFileSync } from 'node:child_process';

// Pacotes sem arquivo de licença no tarball, com o LICENSE conferido na origem (versão exata).
const CONFERIDAS = JSON.parse(readFileSync(join(dirname(fileURLToPath(import.meta.url)), 'licencas-npm-conferidas.json'), 'utf8'));

// ADR-010: o que chega ao hospedeiro.
const PRODUCAO = new Set(['MIT', 'Apache-2.0', 'BSD-2-Clause', 'BSD-3-Clause', '0BSD']);

const PERMITIDAS = new Set([
  // ADR-010
  'MIT', 'Apache-2.0', 'BSD-2-Clause', 'BSD-3-Clause', '0BSD',
  // ADR-018, permissivas
  'ISC', 'Python-2.0', 'PSF-2.0',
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
  const arvore = JSON.parse(execFileSync('npm', ['ls', '--omit=dev', '--all', '--json'], { cwd: dir, encoding: 'utf8' }));
  const nomes = new Set(Object.keys(raiz.peerDependencies ?? {}));
  const coletar = (deps) => {
    for (const [nome, no] of Object.entries(deps ?? {})) {
      if (nomes.has(nome) && !no.dependencies) continue;
      nomes.add(nome);
      coletar(no.dependencies);
    }
  };
  coletar(arvore.dependencies);
  // As dependências de par também chegam ao hospedeiro, com as transitivas delas.
  for (const nome of Object.keys(raiz.peerDependencies ?? {})) {
    const m = join(dir, 'node_modules', nome, 'package.json');
    if (existsSync(m)) for (const d of Object.keys(JSON.parse(readFileSync(m, 'utf8')).dependencies ?? {})) nomes.add(d);
  }
  const problemas = [];
  const vistos = [];
  const fila = [...nomes];
  while (fila.length > 0) {
    const nome = fila.shift();
    const pastaPacote = join(dir, 'node_modules', nome);
    const manifesto = join(pastaPacote, 'package.json');
    if (!existsSync(manifesto)) continue;
    const pkg = JSON.parse(readFileSync(manifesto, 'utf8'));
    for (const d of Object.keys(pkg.dependencies ?? {})) if (!nomes.has(d)) { nomes.add(d); fila.push(d); }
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
  console.log(`${vistos.length} pacotes npm de produção com MIT, Apache-2.0 ou BSD e arquivo de licença (ADR-010):`);
  for (const v of vistos.sort()) console.log(`  ${v}`);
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
    pacotes.push({ id: `${pkg.name}@${pkg.version}`, licenca: licencaDe(pkg) });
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
