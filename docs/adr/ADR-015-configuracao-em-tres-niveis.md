# ADR-015 — O que varia é configuração, em três níveis

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O ArchBoard entra em produtos e clientes diferentes. Várias escolhas da especificação não têm resposta única: quem cria datasets, limites de consulta, transporte de tempo real, recursos ligados, comportamento no app. A diretriz do decisor é transformar em parâmetro tudo o que puder variar.

## Decisão

1. Toda escolha que pode variar entre instalações, tenants ou painéis é parâmetro com valor padrão. Código não decide por constante o que está no catálogo de parâmetros.
2. Há três níveis, do mais amplo ao mais específico:

| Nível | Onde fica | Quem altera | Exemplo |
| --- | --- | --- | --- |
| Instalação | `application.yml`, prefixo `archboard.*` | Quem implanta | Schema do banco, transporte de tempo real, tetos |
| Tenant | Tabela `tenant_setting`, por API e tela | Administrador do tenant ou da plataforma | Quem cria datasets, limites, recursos ligados |
| Painel | JSON do painel | Autor | Tema, intervalo de atualização, modo de layout |

3. Resolução: o valor do painel vale dentro do limite do tenant; o do tenant vale dentro do teto da instalação. A instalação também pode trocar o padrão de uma chave de tenant (`archboard.tenant-defaults.<chave>`); a ordem é valor do tenant, padrão da instalação, padrão do catálogo. Valor fora do limite é recusado na gravação, com mensagem que cita o limite.
4. O núcleo lê parâmetros de tenant pela interface `SettingsProvider`. A implementação padrão usa a tabela; o hospedeiro pode trocar pela sua (por exemplo, um plano de controle de licenças e tenants).
5. Cada parâmetro tem chave estável, tipo, padrão, faixa válida e nível, descritos num catálogo único em `archboard-core`. A tela de parâmetros, a validação e a documentação são geradas desse catálogo.
6. Mudança de parâmetro de tenant gera evento de auditoria e vale sem reiniciar.
7. O catálogo completo está na RFC-005.

## O que não vira parâmetro

As invariantes de segurança da constituição não têm chave de configuração:

- isolamento por tenant;
- escopo vindo do servidor;
- navegador sem SQL, URL ou credencial;
- segredos que não saem do servidor;
- painéis sem JavaScript de autor;
- IA que só propõe.

## Decisões que este ADR fecha

| Questão que estava aberta | Como ficou |
| --- | --- |
| Quem cria datasets no tenant | Parâmetro `datasets.authoring`: `platform` (padrão) ou `tenant-admin` |
| SSE ou WebSocket no tempo real | Parâmetro `archboard.stream.transport`, padrão `sse` |
| Metas e limites não funcionais | Parâmetros de limite, com os padrões da RFC-005 |
| Idiomas | Parâmetro `archboard.locales`, padrão pt-BR, en-US, es |
| Exportação em imagem | Parâmetro `export.image.enabled`, padrão ligado; PDF fica para depois |
| Recortes geográficos do mapa | Registro de GeoJSON por tenant; UF e município do Brasil vêm de fábrica |
| Widget sem versão nativa no app | Parâmetro `mobile.unsupported-widget`: `notice` (padrão), `hide` ou `webview` |
| Quem publica | Parâmetro `publish.self-publish`, padrão desligado |
| Modos de layout disponíveis | Parâmetro `layout.modes-enabled`, padrão grade e canvas |
| Recursos por tenant | Chaves `blueprint.enabled`, `assistant.enabled`, `packages.import-enabled`, `widgets.enabled-types` |

## Consequências

- Um cliente novo é atendido por configuração na maioria dos casos.
- O catálogo de parâmetros é superfície de teste: cada chave tem teste de padrão, de limite e de efeito.
- Parâmetro novo exige entrada no catálogo e no pacote de mudança; não se lê propriedade solta no código.
