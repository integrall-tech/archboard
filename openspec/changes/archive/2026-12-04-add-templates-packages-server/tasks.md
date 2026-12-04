# Tasks: add-templates-packages-server

Em quatro fases, nesta ordem, cada uma com o próprio ciclo de PRs: A (arquivos e widgets), B (templates), C (pacotes) e D (modo serviço). Templates e pacotes dependem dos arquivos.

## 0. Especificação

- [x] 0.1 ADR-027 (modo serviço: JWT, login OIDC, imagem, incorporação), adendos aos ADR-012 (pacotes) e ADR-017 (runtime Java na imagem), RFC-001, RFC-003, RFC-004 e RFC-005 detalhados

## A. Arquivos e widgets

- [x] A.1 `AssetStore` e API `/assets` por tenant (imagens e fontes, sem SVG, conferidas pelo conteúdo), com a suíte de contrato da interface
- [x] A.2 Widget `image` só com arquivos do `/assets` (RFC-003, seção 4.1)
- [x] A.3 Widget `iframe`: origem conferida contra `widgets.iframe-allowed-origins` no núcleo, ao salvar e ao publicar, e de novo no visualizador; `sandbox` sem `allow-scripts` com `allow-same-origin`

## B. Templates

- [x] B.1 Modelo de template sem tenant, com miniatura e categoria (migração `V9`)
- [x] B.2 Carga de templates de produto por arquivo (`archboard/templates/*.json`) ou bean `TemplateProvider` do hospedeiro
- [x] B.3 Salvar painel como template do tenant, com miniatura gerada no navegador
- [x] B.4 Aplicar template com relatório de datasets presentes e ausentes
- [x] B.5 Galeria de templates no designer e na lista de painéis (tela `templates` do contrato)

## C. Pacotes

- [x] C.1 Exportação: manifesto, rascunho dos painéis, definições de dataset do tenant sem segredo, arquivos referenciados
- [x] C.2 Leitura segura do ZIP: tamanho, entradas, tamanho descompactado, taxa de compressão, caminhos e tipos de arquivo
- [x] C.3 `POST /packages/analyze` com relatório de novos, conflitos, datasets ausentes e migrações
- [x] C.4 `POST /packages/import` transacional pelo `PackageImportStore` (ADR-028), com o ZIP de novo e a escolha por painel; ids preservados; arquivos reaproveitados pelo conteúdo ou com id novo
- [x] C.5 Tela de importação com relatório (`open-import`, `import-report`)

## D. Modo serviço

- [x] D.1 Módulo `archboard-server` com `ScopeResolver` por JWT (JWKS dos emissores configurados)
- [x] D.2 Aplicação web própria usando só o que `archboard-react` exporta, com login OIDC e PKCE
- [x] D.3 Telas de administração: usuários e papéis do token (só leitura), conexões, hosts permitidos, IA, limites
- [x] D.4 Imagem Docker `ghcr.io/integrall-tech/archboard-server`, verificação de saúde e documentação de implantação
- [x] D.5 Incorporação por iframe: `POST /embed/tokens`, página `/embed` e `frame-ancestors` por `embed.allowed-origins`

## E. Testes

- [x] E.1 Ida e volta: exportar de um tenant e importar em outro
- [x] E.2 Pacotes maliciosos: caminho fora da raiz, compressão excessiva, tipo de arquivo proibido (SVG)
- [x] E.3 Importação de pacote com `formatVersion` anterior: adiada (proposta no PR de arquivamento, aprovada no merge dele). Hoje só existe o `formatVersion` 1, e não há pacote anterior para testar; o teste de ida com um pacote da versão anterior entra junto com a primeira mudança de formato, como o ADR-012, item 3, já exige de toda migração. A recusa de versão mais nova está coberta (cenário "Pacote mais novo").
- [x] E.4 Suíte de API contra a aplicação de exemplo embarcada e contra o `archboard-server`
- [x] E.5 E2E do modo serviço com token de dois tenants
