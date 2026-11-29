#!/usr/bin/env node
// Confere as licenças das dependências npm de ferramentas que rodam só no build (ADR-018).
// Uso: node scripts/verificar-licencas-npm.mjs <pasta node_modules>
// Falha se algum pacote não declara licença ou declara licença fora da lista do ADR-018.
// Em expressão SPDX com OR, basta uma opção permitida; com AND, todas precisam ser.
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { join } from 'node:path';

const PERMITIDAS = new Set([
  // ADR-010
  'MIT', 'Apache-2.0', 'BSD-2-Clause', 'BSD-3-Clause', '0BSD',
  // ADR-018, permissivas
  'ISC', 'Python-2.0', 'PSF-2.0',
  // ADR-018, copyleft fraco, só no build
  'CDDL-1.0', 'CDDL-1.1', 'EPL-1.0', 'EPL-2.0', 'MPL-2.0', 'LGPL-2.1', 'LGPL-2.1-only', 'LGPL-2.1-or-later',
  'LGPL-3.0', 'LGPL-3.0-only', 'LGPL-3.0-or-later',
]);

const pasta = process.argv[2];
if (!pasta || !existsSync(pasta)) {
  console.error('informe a pasta node_modules; rode "npm ci" antes');
  process.exit(2);
}

const licencaDe = (pkg) => {
  if (typeof pkg.license === 'string') return pkg.license;
  if (pkg.license && typeof pkg.license.type === 'string') return pkg.license.type;
  if (Array.isArray(pkg.licenses)) return pkg.licenses.map((l) => l.type ?? l).join(' OR ');
  return null;
};

const aceita = (expressao) => {
  const limpa = expressao.replace(/[()]/g, ' ').trim();
  return limpa.split(/\s+OR\s+/).some((alternativa) =>
    alternativa.split(/\s+AND\s+/).every((termo) => PERMITIDAS.has(termo.trim())));
};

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
