// Gera os tipos Dart do painel a partir do esquema canônico (ADR-013, ADR-016; add-flutter-renderer, tarefa 1.2).
// A saída vai para flutter/archboard_flutter/lib/src/modelo/painel.g.dart e entra no repositório; o CI regenera e falha
// se houver diferença, como nos tipos TypeScript. Sem dependência: só o Node.
//
// Cada objeto do esquema vira uma classe imutável com fromJson/toJson. Campos que o esquema não define ficam em
// `extras` e voltam na gravação (ADR-012, item 5: o painel preserva o que não conhece).
import { readFile, writeFile, mkdir } from 'node:fs/promises';
import { dirname, join } from 'node:path';

const ESQUEMA = join('painel', 'dashboard.v1.schema.json');
const DESTINO = join('..', 'flutter', 'archboard_flutter', 'lib', 'src', 'modelo', 'painel.g.dart');

/** Classes do esquema cujo nome colide com classes do Flutter (Widget, Theme). */
const COLISOES = new Map([['Widget', 'DashboardWidget'], ['Theme', 'DashboardTheme']]);

/** Palavras reservadas do Dart que aparecem como nome de propriedade. */
const RESERVADAS = new Map([['default', 'defaultValue']]);

const esquema = JSON.parse(await readFile(ESQUEMA, 'utf8'));
const defs = esquema.$defs ?? {};

const maiuscula = (s) => s.charAt(0).toUpperCase() + s.slice(1);
const nomeDaClasse = (no, padrao) => {
  const nome = no.javaType ? no.javaType.split('.').pop() : maiuscula(padrao);
  return COLISOES.get(nome) ?? nome;
};
const nomeDoRef = (ref) => ref.replace('#/$defs/', '');

/** Só os objetos com propriedades viram classe; regras como gridPlacement (só "required") não. */
const ehClasse = (no) => no && no.type === 'object' && no.properties && Object.keys(no.properties).length > 0;

const classes = new Map();
classes.set('Dashboard', { no: esquema, nome: nomeDaClasse(esquema, 'Dashboard') });
for (const [chave, no] of Object.entries(defs)) {
  if (ehClasse(no)) classes.set(chave, { no, nome: nomeDaClasse(no, chave) });
}

/** O tipo Dart de um nó: { tipo, ler(expr), escrever(expr) }. */
function tipoDe(no) {
  if (no.$ref) {
    const alvo = defs[nomeDoRef(no.$ref)];
    if (ehClasse(alvo)) {
      const c = classes.get(nomeDoRef(no.$ref)).nome;
      return { tipo: c, ler: (e) => `${c}.fromJson(Map<String, dynamic>.from(${e} as Map))`, escrever: (e) => `${e}.toJson()` };
    }
    return tipoDe(alvo);
  }
  switch (no.type) {
    case 'string':
      return { tipo: 'String', ler: (e) => `${e} as String`, escrever: (e) => e };
    case 'integer':
      return { tipo: 'int', ler: (e) => `(${e} as num).toInt()`, escrever: (e) => e };
    case 'number':
      return { tipo: 'double', ler: (e) => `(${e} as num).toDouble()`, escrever: (e) => e };
    case 'boolean':
      return { tipo: 'bool', ler: (e) => `${e} as bool`, escrever: (e) => e };
    case 'array': {
      const item = tipoDe(no.items ?? {});
      return {
        tipo: `List<${item.tipo}>`,
        ler: (e) => `[for (final i in (${e} as List)) ${item.ler('i')}]`,
        escrever: (e) => (item.escrever('i') === 'i' ? `List<Object?>.of(${e})` : `[for (final i in ${e}) ${item.escrever('i')}]`),
      };
    }
    case 'object':
      if (no.additionalProperties && no.additionalProperties.type === 'string') {
        return { tipo: 'Map<String, String>', ler: (e) => `Map<String, String>.from(${e} as Map)`, escrever: (e) => e };
      }
      return { tipo: 'Map<String, dynamic>', ler: (e) => `Map<String, dynamic>.from(${e} as Map)`, escrever: (e) => e };
    default:
      return { tipo: 'Object', ler: (e) => e, escrever: (e) => e };
  }
}

const comentario = (texto, recuo) =>
  texto ? texto.split(/(?<=\.)\s+/).map((l) => `${recuo}/// ${l}`).join('\n') + '\n' : '';

function gerarClasse({ no, nome }) {
  const obrigatorios = new Set(no.required ?? []);
  const campos = Object.entries(no.properties).map(([json, prop]) => {
    const dart = RESERVADAS.get(json) ?? json;
    const t = tipoDe(prop);
    const obrigatorio = obrigatorios.has(json);
    return { json, dart, t, obrigatorio, descricao: prop.description };
  });
  const chaves = campos.map((c) => `'${c.json}'`).join(', ');
  let s = comentario(no.description, '');
  s += `class ${nome} {\n`;
  s += `  const ${nome}({\n`;
  for (const c of campos) s += `    ${c.obrigatorio ? 'required ' : ''}this.${c.dart},\n`;
  s += `    this.extras = const {},\n  });\n\n`;
  for (const c of campos) {
    s += comentario(c.descricao, '  ');
    s += `  final ${c.t.tipo}${c.obrigatorio ? '' : '?'} ${c.dart};\n`;
  }
  s += `\n  /// Campos que o esquema não define, e os definidos que vieram com null explícito, preservados na gravação\n  /// (ADR-012, item 5).\n`;
  s += `  final Map<String, dynamic> extras;\n\n`;
  s += `  static const _conhecidas = {${chaves}};\n\n`;
  s += `  factory ${nome}.fromJson(Map<String, dynamic> json) => ${nome}(\n`;
  for (const c of campos) {
    const valor = `json['${c.json}']`;
    const lido = c.t.ler(valor);
    s += c.obrigatorio || lido === valor
      ? `        ${c.dart}: ${lido},\n`
      : `        ${c.dart}: ${valor} == null ? null : ${lido},\n`;
  }
  s += `        extras: {\n          for (final e in json.entries)\n            if (!_conhecidas.contains(e.key) || e.value == null) e.key: e.value,\n        },\n      );\n\n`;
  s += `  Map<String, dynamic> toJson() => {\n          ...extras,\n`;
  for (const c of campos) {
    s += c.obrigatorio
      ? `          '${c.json}': ${c.t.escrever(c.dart)},\n`
      : `          if (${c.dart} != null) '${c.json}': ${c.t.escrever(`${c.dart}!`)},\n`;
  }
  s += `        };\n}\n`;
  return s;
}

let saida = `// Gerado de schema/${ESQUEMA.replace(/\\/g, '/')} por schema/gerar-tipos-dart.mjs. Não edite à mão:
// altere o esquema e rode "npm run gerar" em schema/.
//
// ignore_for_file: use_null_aware_elements

`;
for (const c of classes.values()) saida += gerarClasse(c) + '\n';

await mkdir(dirname(DESTINO), { recursive: true });
await writeFile(DESTINO, saida.trimEnd() + '\n');
console.log(`${classes.size} classes em ${DESTINO}`);
