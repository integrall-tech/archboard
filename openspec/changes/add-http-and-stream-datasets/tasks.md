# Tasks: add-http-and-stream-datasets

## 1. Dataset HTTP

- [ ] 1.1 Definição: método, URL com variáveis, cabeçalhos, corpo, `resultPath`, mapeamento de campos
- [ ] 1.2 Cliente HTTP com tempo limite, tamanho máximo de resposta e sem seguir redirecionamento para host não permitido
- [ ] 1.3 Lista de hosts permitidos por tenant; bloqueio de endereços privados e de metadados
- [ ] 1.4 Injeção de escopo em cabeçalhos e parâmetros reservados
- [ ] 1.5 Formulário de dataset `http` com teste e prévia

## 2. Segredos

- [ ] 2.1 Cifra de segredos em repouso com chave fora do banco
- [ ] 2.2 API que nunca devolve o segredo; só indica se está definido

## 3. Stream

- [ ] 3.1 Definição: protocolo, endereço, tópico, formato, modo `replace` ou `append` com janela
- [ ] 3.2 Cliente MQTT e cliente WebSocket no servidor, com reconexão
- [ ] 3.3 Gerenciador de assinaturas: uma por dataset ativo, encerrada sem espectadores
- [ ] 3.4 Filtro de escopo por mensagem
- [ ] 3.5 Canal SSE com retomada por `Last-Event-ID`
- [ ] 3.6 Limites por tenant e amostragem acima do limite
- [ ] 3.7 Spike: medir SSE com 200 espectadores; registrar no ADR-011

## 4. Visualizador

- [ ] 4.1 Um canal SSE por dataset, compartilhado entre widgets
- [ ] 4.2 Aplicação de `replace` e `append` aos dados do widget
- [ ] 4.3 Indicador de conexão no widget e reconexão automática

## 5. Testes

- [ ] 5.1 Recusa de host não permitido e de endereço privado
- [ ] 5.2 Isolamento de mensagens entre tenants no mesmo tópico
- [ ] 5.3 Queda e retorno do broker
- [ ] 5.4 Verificação de que nenhuma resposta de API contém segredo
