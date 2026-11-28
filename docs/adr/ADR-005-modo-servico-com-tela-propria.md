# ADR-005 — Modo serviço entrega API e tela própria

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

No modo serviço, o servidor pode expor só a API ou também uma interface pronta.

## Decisão

`archboard-server` entrega:

- a API `/api/archboard/v1`;
- uma aplicação web própria com lista de painéis, designer, visualizador, catálogo de datasets, conexões, publicações e administração;
- as migrações do banco.

A aplicação web é feita com o mesmo pacote `archboard-react` que os produtos usam no modo embarcado. Ela é o primeiro consumidor do pacote e não pode usar nada que o pacote não exporte.

Identidade no modo serviço: JWT assinado por um emissor configurado (o produto chamador ou um provedor OIDC). O servidor não mantém senha de usuário.

## Consequências

- O serviço é utilizável sozinho, inclusive por produtos que não são Java.
- A tela própria serve de teste contínuo do pacote React.
- Há mais uma aplicação para manter, com tema e rotas próprias.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Só a API | Cada produto teria de montar todas as telas de administração |
