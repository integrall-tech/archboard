# Change: Envio agendado de painéis

## Why

O pedido ArchBoard-001 do VendaX Delivery (21/12/2026), itens 1 a 5: clientes precisam receber alguns painéis publicados sem entrar no sistema (devoluções do mês, resumo semanal, cargas paradas). Quem lê esses painéis, como o comercial e a diretoria, não abre o sistema todo dia. O pedido é de uma função genérica, para qualquer hospedeiro.

Hoje não existe agenda nem envio, e o servidor não sabe desenhar um painel: a exportação em imagem roda só no navegador [confirmado]. O ADR-006 tinha deixado a exportação agendada fora da v1; o ADR-031 a traz, com as decisões de desenho, escopo e entrega.

## What Changes

- **Agenda por painel** (`dashboard_schedule`): frequência diária, semanal ou mensal, hora no fuso do tenant (`schedule.timezone`), formato `png` ou `pdf`, grupos de destinatários, canal e estado ativa ou pausada. Envia a publicação vigente em cada ocorrência, sempre com o link para abrir o painel.
- **Interfaces do hospedeiro** no núcleo, opcionais:
  - `RecipientDirectory`: grupos do tenant e membros de um grupo;
  - `UserScopeResolver`: escopo de um usuário sem requisição;
  - `DeliveryChannel`: entrega do arquivo e do link, sem credencial no ArchBoard;
  - `DashboardRenderer`: desenho de uma publicação com um escopo.
- **Escopo de cada destinatário:** só recebe quem poderia abrir a publicação; o desenho é feito com o escopo dele, e destinatários com escopo idêntico compartilham um desenho.
- **Tíquete de desenho** (`Authorization: Render`) aceito só nas rotas `/display/*`, limitado à publicação e ao escopo dele.
- **Execução:** verificação periódica no starter, reserva da ocorrência no banco para várias instâncias, repetição até `schedule.max-attempts` com espera de `schedule.retry-interval`, e só a ocorrência vencida mais recente depois de uma parada.
- **Histórico** (`dashboard_delivery`) sem conteúdo: quando, grupo, publicação e versão, quantidade de destinatários, tentativa, resultado e código do erro.
- **API** `/schedules`, `/schedules/{id}/deliveries` e `/schedules/options`, com a ação `SCHEDULE`; auditoria de cada alteração e de cada envio.
- **Módulo novo `archboard-render`**: implementação padrão do `DashboardRenderer` pelo Chromium sem tela, por CDP com o cliente WebSocket do JDK, só com JDK e Jackson.
- **React:** componente `DashboardSnapshot` (página de desenho que o hospedeiro serve) e componente `DashboardSchedules` (agendas de um painel, formulário e histórico), com a ação "Agendar envio" na lista de painéis.
- **Parâmetros** novos na RFC-005: instalação (`schedule.available`, `schedule.poll-interval`, `schedule.history-days`, `render.*`) e tenant (`schedule.enabled`, `schedule.timezone`, `schedule.formats`, `schedule.open-url`, `schedule.max-per-tenant`, `schedule.max-recipients`, `schedule.max-attempts`, `schedule.retry-interval`, `render.viewport-width`).

Fora deste pacote: o envio agendado no modo serviço (`archboard-server`), que precisa de implementações configuráveis de grupos e canal (ADR-031, item 12); exportação manual em PDF; alertas por limite.

## Impact

- Specs: `scheduled-delivery` (nova) e `viewer` (requisito novo "Página de desenho").
- Código: `archboard-core`, `archboard-jpa` (duas tabelas e migração), `archboard-rest`, `archboard-spring-boot-starter`, módulo novo `archboard-render`, `web/archboard-react`, `examples/` (implementações de exemplo das interfaces) e protótipo. Sem mudança no formato do painel nem no Flutter.
- Compatibilidade: tudo vem desligado (`schedule.available` e `schedule.enabled`). Hospedeiro que não liga a função não muda nada.
- Hospedeiro que liga: instala o Chromium, serve a rota com o `DashboardSnapshot` e implementa as três interfaces de grupos, escopo e canal.
- Publicação: Java e `@archbase/archboard-react` 0.10.0, depois do `add-param-options` (0.9.0), com a confirmação do decisor.
- Decisão: ADR-031; parâmetros na RFC-005; rotas, interfaces, módulo e tabelas na RFC-001.
