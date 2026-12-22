---
title: Envio agendado
---

# Envio agendado

Quem publica um painel pode agendar o envio dele, como imagem ou PDF, a grupos de pessoas: todo dia, toda semana ou todo mês, num horário do fuso do tenant (ADR-031). O ArchBoard guarda a agenda, decide quando enviar, desenha o painel com o escopo de cada pessoa e registra o histórico. O produto que embarca o ArchBoard fornece quem recebe, como chega e o navegador que desenha.

Cada pessoa recebe só o que veria ao abrir o painel. Duas pessoas com escopos diferentes recebem desenhos diferentes, mesmo no mesmo grupo.

## 1. O que o hospedeiro fornece

Quatro interfaces do núcleo, no pacote `tech.integrall.archboard.core.agenda`. Basta declarar cada uma como bean do Spring:

| Interface | Para quê |
|---|---|
| `RecipientDirectory` | Os grupos do tenant, mostrados no formulário da agenda (`groups`), e os membros de cada grupo no momento do envio (`members`). O ArchBoard guarda só o identificador do grupo. |
| `UserScopeResolver` | O escopo de uma pessoa sem requisição: os mesmos papéis e atributos que ela teria ao abrir o painel. Quem não é encontrado ou está inativo não recebe. |
| `DeliveryChannel` | Um canal de entrega, como e-mail ou mensagem. Pode haver vários; cada um tem uma chave (`key`), que fica gravada na agenda. O canal resolve o endereço pelo identificador do usuário: o ArchBoard não guarda endereço nem credencial. |
| `DashboardRenderer` | O desenho do painel. A implementação padrão está no módulo `archboard-render` (seção 2). |

O exemplo em `examples/archboard-exemplo` traz uma implementação de cada uma: `GruposDoExemplo`, `TokensFixosScopeResolver` e `CanalEmPasta`, que grava os arquivos numa pasta.

O canal recebe um `Delivery`: os destinatários, o título, o link para abrir o painel, o arquivo e a chave do texto padrão da mensagem (`schedule.delivery.message`, nos três idiomas). Responda `DeliveryResult.sent(n)` com quantos destinatários foram aceitos, ou `DeliveryResult.failed(codigo)`. Uma exceção conta como falha, com o código `schedule.channel.failed`.

Sem alguma dessas interfaces, as rotas `/schedules` respondem `schedule.unavailable` (501), e a lista de painéis não mostra "Agendar envio".

## 2. O desenho por Chromium

O módulo `archboard-render` abre o painel num Chromium sem tela, pelo protocolo DevTools, e captura a página. Ele não traz o Chromium: instale o navegador na máquina ou na imagem do servidor.

```xml
<dependency>
  <groupId>tech.integrall.archboard</groupId>
  <artifactId>archboard-render</artifactId>
  <version>${archboard.version}</version>
</dependency>
```

O Chromium abre uma página do próprio hospedeiro, a **rota de desenho**, com um tíquete de uso único no fragmento (`#ticket=…`). A página monta só o `DashboardSnapshot`, sem login:

```tsx
<MantineProvider forceColorScheme="light">
  <ArchBoardProvider baseUrl="/api/archboard/v1" widgets={builtinWidgets}>
    <DashboardSnapshot />
  </ArchBoardProvider>
</MantineProvider>
```

O tíquete vale só para aquele desenho, até `render.timeout`, e chega à API só no cabeçalho `Authorization: Render`. Um filtro de segurança do hospedeiro precisa deixar passar `{api-path}/display/**` sem sessão, como no telão por link. A aplicação web do modo serviço já traz essa página em `desenho.html`.

A página marca o elemento raiz com `data-archboard-snapshot="ready"` quando todos os widgets terminam. Se algum widget falhar, a marca é `"error"`, com o código em `data-archboard-snapshot-error`, e o envio fica no histórico como falha. Imagens do repositório de arquivos não aparecem no painel enviado.

## 3. Parâmetros

Da instalação (`archboard.*` no `application.yml`):

| Parâmetro | Padrão | Para quê |
|---|---|---|
| `schedule.available` | `false` | Liga o envio agendado na instalação e a verificação periódica |
| `schedule.poll-interval` | `1m` | Intervalo da verificação de agendas vencidas |
| `schedule.history-days` | `180` | Retenção do histórico de envios |
| `render.chromium-path` | — | Caminho do Chromium; sem ele, a implementação padrão não sobe |
| `render.page-url` | — | Endereço da rota de desenho, visto pelo Chromium da instalação |
| `render.timeout` | `60s` | Tempo máximo de um desenho e validade do tíquete |
| `render.max-concurrent` | `2` | Desenhos ao mesmo tempo por instância |

Do tenant (tela de parâmetros ou `PUT /settings/{chave}`):

| Parâmetro | Padrão | Para quê |
|---|---|---|
| `schedule.enabled` | `false` | Liga o envio agendado no tenant |
| `schedule.timezone` | `America/Sao_Paulo` | Fuso das horas das agendas |
| `schedule.formats` | `png, pdf` | Formatos permitidos |
| `schedule.open-url` | vazio | Endereço para abrir o painel na mensagem, com `{dashboardId}` e `{releaseId}`; vazio impede criar agenda |
| `schedule.max-per-tenant` | `20` | Agendas ativas por tenant |
| `schedule.max-recipients` | `500` | Destinatários por ocorrência, somando os grupos |
| `schedule.max-attempts` | `3` | Tentativas por ocorrência e por desenho |
| `schedule.retry-interval` | `10m` | Espera entre tentativas |
| `render.viewport-width` | `1280` | Largura do desenho de painel em grade; o canvas usa o próprio tamanho |

## 4. Exemplo

```yaml
archboard:
  schedule:
    available: true
  render:
    chromium-path: /usr/bin/chromium
    page-url: https://erp.exemplo.com/archboard/desenho.html
  tenant-defaults:
    schedule.enabled: true
    schedule.open-url: https://erp.exemplo.com/paineis/{dashboardId}
```

Quem pode agendar: a ação `SCHEDULE`, que o papel `DASH_PUBLISHER` tem. A agenda envia sempre a publicação vigente do painel; um painel sem publicação fica com a ocorrência pulada no histórico (`schedule.no-release`).

## 5. Histórico e falhas

Cada ocorrência deixa uma linha por desenho no histórico (`GET /schedules/{id}/deliveries`, e a tabela na gaveta da agenda), com o grupo, a versão, quantos destinatários, a tentativa, o resultado e o código da falha. O histórico não guarda o arquivo, o escopo, os endereços nem quem recebeu.

Uma falha é repetida depois de `schedule.retry-interval`, até `schedule.max-attempts` tentativas. Em várias instâncias, cada ocorrência é reservada no banco, e só uma instância a envia.
