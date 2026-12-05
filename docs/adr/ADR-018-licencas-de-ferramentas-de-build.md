# ADR-018 — Licenças de ferramentas que rodam só no build

- **Status:** Aceito
- **Data:** 2026-11-29
- **Decisor:** Edson Martins

## Contexto

O ADR-016 adotou geradores de código a partir do JSON Schema: o jsonschema2pojo para as classes Java e um gerador de tipos TypeScript. Os dois rodam só no build e não entram em nenhum artefato publicado. As dependências deles, porém, ficam fora da regra MIT, Apache-2.0 e BSD do ADR-010 e das exceções do ADR-017:

| Ferramenta | Dependência | Licença declarada | Situação |
| --- | --- | --- | --- |
| `jsonschema2pojo-maven-plugin` 1.3.3 | `com.sun.codemodel:codemodel` 2.6 | CDDL-1.1 ou GPL-2.0 | [confirmado no pom] |
| `jsonschema2pojo-maven-plugin` 1.3.3 | `javax.json.bind:javax.json.bind-api` 1.0 | CDDL-1.1 ou GPL-2.0 | [confirmado no pom] |
| `jsonschema2pojo-maven-plugin` 1.3.3 | `jakarta.json.bind:jakarta.json.bind-api` 2.0.0 | EPL-2.0 ou GPL-2.0 com Classpath Exception | [confirmado no pom] |
| `json-schema-to-typescript` 16.0.0 | `argparse` 2.0.1 (via `js-yaml`) | Python-2.0 | [confirmado no `package.json`] |

O código que esses geradores produzem é nosso. A licença da ferramenta não passa para a saída, como não passa a licença de um compilador [inferência: é o entendimento usual para geradores; as quatro licenças acima não reivindicam a saída].

## Decisão

1. **Ferramenta só de build** é a que roda no build ou no CI e não entra em artefato publicado: jar, pacote npm, pacote Dart, imagem ou aplicação de exemplo. Plugins Maven, CLIs chamadas por script e suas dependências se encaixam aqui.
2. Para essas ferramentas, e só para elas, também são admitidas, além de MIT, Apache-2.0 e BSD:
   - ISC, Python-2.0 e PSF-2.0, que são permissivas;
   - CDDL-1.0, CDDL-1.1, EPL-1.0, EPL-2.0, MPL-2.0, LGPL-2.1 e LGPL-3.0, que são copyleft fraco.
3. Quando a dependência oferece a opção GPL ao lado de outra licença, o projeto usa a outra.
4. Continuam proibidas, também no build: licença só GPL, AGPL, SSPL e source-available.
5. A saída da ferramenta (classes Java, tipos TypeScript) é código do projeto e segue a licença do projeto.
6. Toda ferramenta só de build é registrada em `THIRD_PARTY.md`, na seção de ferramentas de build, com as dependências fora de MIT, Apache e BSD nomeadas. As dependências npm das ferramentas em `schema/` são conferidas no CI por `scripts/verificar-licencas-npm.mjs`.
7. Se a ferramenta passar a entrar em artefato publicado, deixa de valer este ADR e voltam a valer o ADR-010 e o ADR-017.

## Consequências

- O jsonschema2pojo e o json-schema-to-typescript podem ser usados como o ADR-016 previu.
- A auditoria do build fica separada da auditoria do produto: a primeira aceita copyleft fraco, a segunda não.
- Uma ferramenta nova com licença fora da lista do item 2 precisa de outro ADR.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Geradores próprios, sem dependências | Custo de manter dois geradores para ganhar só a pureza da lista de licenças do build |
| Classes Java escritas à mão | Abandona a geração prevista no ADR-012 e no ADR-016 |
| Admitir qualquer licença no build | GPL e AGPL em ferramentas ainda trazem risco de distribuição acidental |

## Adendo de 04/12/2026 — Site de documentação (ADR-029) [proposto ao decisor]

A árvore npm do site (`site/`, Docusaurus, Mermaid e a busca local) só roda no build, e o resultado é o site estático no GitHub Pages, sem relação com os artefatos do produto. Ela traz licenças fora das listas atuais, todas conferidas em 04/12/2026 [confirmado: `npm run licencas` em `site/`]:

| Licença | Pacotes | Natureza |
| --- | --- | --- |
| CC0-1.0, Unlicense | `mdn-data` (dados de CSS), `robust-predicates` (geometria do Mermaid) | Domínio público |
| BlueOak-1.0.0 | `graceful-fs`, `sax` | Permissiva, como a MIT |
| CC-BY-4.0 | `caniuse-lite` | Dados de suporte de navegadores, usados só no build |
| MPL-1.1 | `lunr-languages` | Copyleft fraco por arquivo; vai sem modificação no JavaScript da busca do site |

Ficam admitidas **só em árvores de build e no site de documentação**, ao lado das já previstas neste ADR. A lista de produção (ADR-010, adendos ao ADR-017) não muda, salvo a correção abaixo.

Correção: a MIT-0, aprovada pelo adendo ao ADR-017, faltava no `scripts/verificar-licencas-npm.mjs`; passa a constar nas duas listas. Pacotes que trazem o arquivo de licença mas não a declaram no `package.json` (`khroma`, `require-like`, ambos MIT) entram em `scripts/licencas-npm-conferidas.json`, que agora vale também para as árvores de build.

