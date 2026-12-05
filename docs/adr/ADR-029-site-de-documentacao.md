# ADR-029 — Site de documentação em Docusaurus

- **Status:** Aceito
- **Data:** 2026-12-04
- **Decisor:** Edson Martins

## Contexto

A documentação do ArchBoard está em Markdown dentro de `docs/`: ADRs, RFCs, contrato de telas e guias em `docs/referencia`. Serve a quem desenvolve o projeto, mas não a quem integra o produto: falta navegação, busca, diagramas e telas de exemplo. As outras documentações da IntegrAllTech são feitas em Docusaurus (por exemplo, `mentors-ipaas-documentation`: Docusaurus 3.10, busca local, Mermaid, pt-BR). [confirmado]

O ADR-013 manda todo o código num repositório único. [confirmado]

## Decisão

1. **Site em `site/`, neste repositório**, com Docusaurus 3.10 (`preset-classic`), a documentação servida na raiz do site, em pt-BR. Fica junto do código para que documentação, diagramas e capturas mudem no mesmo pull request da funcionalidade. O ADR-013 ganha a pasta `site/` na estrutura.
2. **Diagramas em Mermaid** (`@docusaurus/theme-mermaid`), no próprio texto: arquitetura e modos de execução, fluxo de dados com escopo, publicação, blueprint, assistente, importação de pacote, identidade por JWT e incorporação por iframe.
3. **Telas de exemplo geradas por script**, e não tiradas à mão. Um script Playwright (`site/scripts/capturas`) abre as páginas de exemplo do pacote React, com os dados de `prototype/fixtures.json`, e grava as imagens em `site/static/img/telas`. Para atualizar as telas de uma versão, basta rodar o script.
4. **Referências geradas da fonte:** o catálogo de parâmetros vem do `SettingsCatalog` e dos rótulos nos três idiomas, como a de conectores no Mentors; a API, do código dos controladores. A geração entra em fases, depois do esqueleto.
5. **Busca local** (`@easyops-cn/docusaurus-search-local`), sem serviço externo.
6. **Publicação adiada.** O site não é publicado por enquanto: vai ser juntado ao site do archbase.dev, que reunirá a documentação de todos os produtos numa página só (decisão do decisor em 04/12/2026). Até lá, o site é montado no CI e localmente (`npm run start` ou `npm run build && npm run serve` em `site/`). O endereço e o `baseUrl` do `docusaurus.config.ts` mudam quando a forma de publicação for decidida.
7. **CI:** um job "Site de documentação" monta o site com `onBrokenLinks: 'throw'` e confere as licenças da árvore npm. Fica fora dos checks obrigatórios até estabilizar.
8. **Licenças:** Docusaurus, o tema Mermaid e a busca local são MIT, e só rodam no build (ADR-018). O site publicado não leva dependência de produção do ArchBoard.

## Conteúdo inicial

Introdução e conceitos; embarcar o starter (guia do VendaX); modo serviço (implantação e incorporação); editor e widgets; datasets e conexões; blueprint e linguagem de expressões; assistente de IA; templates e pacotes; segurança e multi-tenant; referência de parâmetros e de API; novidades por versão.

## Alternativas consideradas

- **Repositório próprio** (`archboard-documentation`), como o Mentors: evolui sem o CI do produto, mas contraria o ADR-013 e separa a documentação do código que ela descreve; as capturas teriam de buscar o código de outro repositório.
- **GitHub Pages** ou **imagem nginx**, como no Mentors: ficam para depois, quando o site for juntado ao archbase.dev.

## Consequências

- A pasta `site/` tem a própria árvore npm, com o mesmo padrão de licenças dos outros pacotes web.
- Uma funcionalidade nova pede, no mesmo pull request, a página e, se mudar tela, as capturas regeneradas.
- Os documentos de `docs/` (ADRs, RFCs, contrato de telas) continuam onde estão: o site os cita, não os move.
