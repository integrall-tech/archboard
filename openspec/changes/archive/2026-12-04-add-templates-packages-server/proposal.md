# Change: Templates, pacotes e modo serviço

## Why

Para levar painéis entre ambientes e tenants, e para o produto rodar sozinho, faltam os templates, a importação e exportação de pacotes e o empacotamento como serviço.

## What Changes

- Adiciona templates de produto e de tenant, com aplicação que lista datasets ausentes.
- Adiciona exportação e importação de pacotes ZIP com manifesto, análise prévia e relatório.
- Adiciona o módulo `archboard-server`: identidade por JWT, aplicação web própria, imagem Docker.
- Adiciona as telas de administração do modo serviço.
- Adiciona a incorporação por iframe com token de curta duração.
- Adiciona o repositório de arquivos (`AssetStore`, `/assets`) e os widgets `image` e `iframe`, vindos do pacote `add-viewer-and-widgets`.

## Impact

- Specs novas: `packaging`.
- Referências: ADR-005, ADR-012 e adendo de 04/12/2026, ADR-017 e adendo de 04/12/2026, ADR-027, ADR-028; RFC-001 (seção 7), RFC-003 (seção 4.1), RFC-004 (seções 4 e 5), RFC-005.
- Artefatos novos: módulo `archboard-server` (aplicação, fora do Maven Central) e a imagem `ghcr.io/integrall-tech/archboard-server`.
- Contrato de tela: telas `templates` e `import-report` do protótipo.
