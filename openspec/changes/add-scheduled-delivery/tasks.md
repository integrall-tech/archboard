## 1. Protótipo e contrato

- [x] 1.1 Protótipo com a ação "Agendar envio" na lista de painéis e a gaveta de agendas (lista, formulário e histórico); contrato de telas com `open-schedules`, `schedules-drawer`, `schedules-table`, `schedule-form` e `schedule-history`

## 2. Núcleo

- [x] 2.1 Interfaces `RecipientDirectory`, `UserScopeResolver`, `DeliveryChannel` e `DashboardRenderer`; disponibilidade da função pelos dois parâmetros e pela presença das interfaces, com teste
- [x] 2.2 Modelo da agenda e cálculo da próxima ocorrência (diária, semanal, mensal com último dia) no fuso do tenant, com horário de verão, com teste
- [x] 2.3 Validação da agenda: painel do tenant, formato liberado, grupos e canal existentes, `schedule.open-url` preenchido, limite de agendas ativas; erros `problem+json` com código estável em pt-BR, en-US e es, com teste
- [x] 2.4 Execução de uma ocorrência: publicação vigente, membros dos grupos, limite de destinatários, escopo por usuário, conferência de acesso como no visualizador, agrupamento por escopo idêntico (por usuário quando um dataset usa `:scope.userId`), desenho e entrega, com teste
- [x] 2.5 Tíquete de desenho no `CacheStore`, aceito só em `/display/*` para a publicação e o escopo dele, apagado ao fim, com teste
- [x] 2.6 Repetição até `schedule.max-attempts`, espera de `schedule.retry-interval`, ocorrência mais recente depois de parada e as anteriores como puladas, com teste
- [x] 2.7 Histórico sem conteúdo e auditoria das alterações e dos envios, com teste
- [x] 2.8 Ação `SCHEDULE` sobre `DASHBOARD`, permitida a `DASH_PUBLISHER` na implementação padrão, com teste

## 3. JPA

- [x] 3.1 Tabelas `dashboard_schedule` e `dashboard_delivery` com `tenant_id` e índices, migração e repositórios; reserva da ocorrência por atualização condicional, com teste de duas instâncias concorrentes no PostgreSQL
- [x] 3.2 Limpeza do histórico por `schedule.history-days`, com teste

## 4. API

- [x] 4.1 `/schedules` (listar, criar, ler, alterar, pausar, retomar, excluir), `/schedules/{id}/deliveries` e `/schedules/options`, com teste da API e na suíte comum (`ApiSuiteContract`)
- [x] 4.2 `/settings/effective` informa se a agenda está disponível no tenant, com teste

## 5. Starter

- [x] 5.1 Autoconfiguração da verificação periódica (`schedule.poll-interval`), dos beans opcionais e do renderizador padrão quando o `archboard-render` está no classpath, com teste

## 6. Módulo `archboard-render`

- [x] 6.1 Módulo com JDK 17 e Jackson; Chromium por `render.chromium-path`, CDP pelo cliente WebSocket do JDK, espera do sinal de pronto, PNG da página inteira e PDF; `render.timeout` e `render.max-concurrent`, com teste contra o Chromium do CI
- [x] 6.2 Registro do Chromium como requisito de instalação no `THIRD_PARTY.md` e verificação de licenças do módulo

## 7. React

- [x] 7.1 `DashboardSnapshot`: tíquete no fragmento, chamadas com `Authorization: Render`, sem animações, marca de pronto quando todos os widgets terminam, com teste
- [x] 7.2 `DashboardSchedules` e a ação "Agendar envio" na lista de painéis, conforme o protótipo; textos em pt-BR, en-US e es, com teste
- [x] 7.3 README e RFC-003 com os dois componentes

## 8. Exemplo e documentação

- [x] 8.1 `examples/`: implementações de exemplo das três interfaces do hospedeiro e a rota com o `DashboardSnapshot`
- [x] 8.2 Guia do hospedeiro no site de documentação: Chromium, rota de desenho, interfaces e parâmetros

## 9. Aceite

- [x] 9.1 Teste de ponta a ponta com o Chromium: painel publicado enviado no horário do fuso do tenant a dois grupos de revendas diferentes, cada grupo só com a sua revenda
- [x] 9.2 Teste de ponta a ponta: envio que falha fica no histórico com o código e não é repetido além do limite

## 10. Publicação

- [ ] 10.1 Java e `@archbase/archboard-react` 0.10.0 (tags `java-v0.10.0` e `react-v0.10.0`, com a confirmação do decisor)
