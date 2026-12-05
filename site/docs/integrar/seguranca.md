---
title: Segurança
---

# Segurança

O ArchBoard trata segurança como invariante, não como opção. Resumo do que vale nos dois modos:

| Tema | Como é tratado |
| --- | --- |
| Isolamento entre tenants | Chave de tenant em toda tabela e filtro em toda leitura; testado com dois tenants nos dois modos |
| Identidade | Escopo resolvido no servidor (`ScopeResolver` ou JWT validado por JWKS); nada do navegador decide o tenant |
| Dados | O navegador pede por painel, widget e dataset; consulta, endereço e credencial ficam no servidor |
| Conexões | Senhas cifradas com a chave mestra da instalação; datasets SQL exigem usuário sem escrita |
| Saída para a rede | Hosts permitidos por tenant e bloqueio de endereços privados para datasets HTTP |
| Conteúdo | Sem JavaScript de autor; Markdown restrito; imagens só do repositório (sem SVG); iframe isolado e com origens permitidas |
| Arquivos e pacotes | Tipo conferido pelo conteúdo; ZIP com limites de tamanho, entradas, compressão e caminhos |
| Embutir | `frame-ancestors` pelas origens do tenant; o resto do servidor não abre em iframe |
| IA | Só propõe; recebe metadados, não dados, salvo opção do tenant |
| Auditoria | Gravação, publicação, links, pacotes, templates, arquivos e decisões da IA ficam registrados |

## Licenças

O ArchBoard é Apache-2.0. As dependências são só MIT, ISC, Apache-2.0 e BSD, conferidas no build; as exceções (APIs Jakarta, ferramentas de teste e de build, o runtime e o sistema base da imagem, schemas XML embutidos no Tomcat) estão registradas nas decisões de arquitetura e no `THIRD_PARTY.md`.
