# ArchBoard — pacote de especificação

Especificação do ArchBoard, o editor de painéis de indicadores: decisões, desenho, pacotes de mudança e protótipo.

## Conteúdo

| Pasta | O que há |
| --- | --- |
| `CONSTITUTION.md` | Princípios e invariantes do projeto |
| `docs/adr/` | 17 ADRs, todos aceitos |
| `docs/rfc/` | 5 RFCs: arquitetura; dados e segurança; designer e widgets; interações, IA, publicação e pacotes; catálogo de configuração |
| `docs/prototipo/contrato-de-telas.md` | Contrato de tela: telas, regiões e valores esperados |
| `openspec/project.md` | Contexto do projeto e ordem dos pacotes |
| `openspec/changes/` | 9 change packages, cada um com `proposal.md`, `tasks.md` e `specs/` |
| `prototype/index.html` | Protótipo navegável, arquivo único |
| `prototype/fixtures.json` | Dados falsos do protótipo, para os testes E2E |

## Ordem de leitura

1. `CONSTITUTION.md`.
2. ADR-001 a ADR-017.
3. RFC-001 (arquitetura) e RFC-002 (dados e segurança).
4. RFC-005, para ver o que é parâmetro.
5. O protótipo, aberto no navegador.
6. `openspec/project.md` e os pacotes, na ordem.

## Pacotes de mudança

| Ordem | Pacote | Entrega |
| --- | --- | --- |
| 1 | `add-core-foundation` | Núcleo, modelo, datasets `sql`, `provider` e `static`, escopo, catálogo de parâmetros |
| 2 | `add-viewer-and-widgets` | Pacote React, visualizador em grade, catálogo de widgets |
| 3 | `add-grid-designer` | Designer em grade, filtros, versões, publicação, tela de parâmetros |
| 4 | `add-free-canvas` | Canvas livre, telão, link de exibição |
| 5 | `add-http-and-stream-datasets` | Datasets HTTP, WebSocket e MQTT |
| 6 | `add-blueprint` | Interações por blueprint e linguagem de expressões |
| 7 | `add-design-assistant` | Assistente de IA no designer |
| 8 | `add-templates-packages-server` | Templates, pacotes e modo serviço |
| 9 | `add-flutter-renderer` | Visualizador nativo em Flutter |

## Decisões fechadas em 28/11/2026

| Tema | Decisão | Onde |
| --- | --- | --- |
| Nome | ArchBoard | ADR-013 |
| Repositório | Único, com `java/`, `web/`, `flutter/` e `schema/` | ADR-013 |
| Flutter | Visualizador nativo na v1; editor só na web | ADR-014 |
| ADRs 007 a 012 | Aceitos | `docs/adr` |
| Pontos variáveis | Parâmetros em três níveis: instalação, tenant e painel | ADR-015, RFC-005 |
| Editor de nós | `@xyflow/react` | ADR-010 |
| Linguagem de expressões | Interpretador próprio em TypeScript, Java e Dart | ADR-008 |
| Tempo real | Transporte configurável, padrão SSE | ADR-011 |
| Licenças do backend | Exceções só para APIs Jakarta, testes e `examples/` | ADR-017 |
| Validação no núcleo | Analisador léxico de SQL e validador de painel próprios, sem dependência nova | ADR-016 |
| Escrita no banco de origem | Proibida: transação somente leitura e inspeção de privilégios | RFC-002 |
| Escopo por atributo | Recusa sem o atributo, salvo papel de bypass do dataset | RFC-002 |
| Recursos da plataforma | Tabelas próprias, papel `PLATFORM_ADMIN` | RFC-001, RFC-002 |
| 3D, vídeo ao vivo, GIS | Pacotes de widgets opcionais, fora do núcleo da v1 | ADR-006 |
| Exportação | Imagem na v1, por parâmetro; PDF depois | ADR-006, ADR-015 |

## O que não é decisão, e fica como tarefa

- Conferir o arquivo LICENSE de cada dependência antes de adotar, em especial as do Flutter (`fl_chart` está como inferência no ADR-014).
- Teste de integração de react-grid-layout com React 19 e Mantine em execução. As dependências de par são compatíveis no registro npm.
- Teste de carga do tempo real com 200 espectadores, para validar o padrão SSE.
- `groupId` Maven e escopo npm, definidos na criação do repositório conforme o padrão da casa.
- Primeiro uso embarcado: assumido como o VendaX. Os indicadores do piloto entram como datasets do catálogo, sem mudar a especificação.

## Validação

Os nove pacotes passaram em `openspec validate --all --strict` em 28/11/2026. O protótipo foi aberto em navegador e percorrido em todas as telas, sem erro de script. Versões, licenças e dependências de par das bibliotecas web foram conferidas no registro npm na mesma data.
