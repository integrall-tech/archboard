---
title: Arquitetura
---

# Arquitetura

O ArchBoard é um núcleo Java sem dependência de framework, cercado por módulos que o ligam ao mundo: persistência, API, conectores e os dois modos de entrega. O frontend é um pacote React, e os apps usarão um visualizador nativo em Flutter.

```mermaid
flowchart TB
  subgraph Frontend
    R["@archbase/archboard-react<br/>editor, visualizador, widgets, cliente"]
    WEB["archboard-web<br/>aplicação do modo serviço"]
  end
  subgraph Java
    REST["archboard-rest<br/>API /api/archboard/v1"]
    CORE["archboard-core<br/>modelo, datasets, escopo, regras<br/>(só JDK e Jackson)"]
    JPA["archboard-jpa<br/>schema archboard"]
    MQTT["archboard-mqtt<br/>tempo real por MQTT"]
    AI["archboard-assistant<br/>assistente de IA padrão"]
    ST["archboard-spring-boot-starter<br/>modo embarcado"]
    SRV["archboard-server<br/>modo serviço"]
    AB["archboard-archbase<br/>adaptadores Archbase"]
  end
  WEB --> R
  R -->|HTTP + SSE| REST
  REST --> CORE
  JPA --> CORE
  MQTT --> CORE
  AI --> CORE
  ST --> REST
  ST --> JPA
  SRV --> ST
  AB --> ST
```

## Princípios

- **Regra de negócio fica no núcleo.** O starter e o servidor só configuram; a API só traduz HTTP.
- **O que varia é parâmetro.** Limites, tipos permitidos e comportamentos vêm do catálogo de parâmetros, por instalação ou por tenant, nunca de constantes no código.
- **Extensível por interfaces.** O produto pode trocar o armazenamento, o resolvedor de escopo, os providers de dados, o assistente de IA e os templates do produto. Cada interface tem uma suíte de contrato que a implementação precisa passar.
- **Mesma API nos dois modos.** Uma suíte de testes única roda contra o modo embarcado e contra o servidor.

## Módulos

| Módulo | Para quê |
| --- | --- |
| `archboard-core` | Modelo do painel, datasets, escopo, permissões, parâmetros, templates, pacotes |
| `archboard-jpa` | Persistência no schema `archboard` do PostgreSQL, com migrações próprias |
| `archboard-rest` | A API `/api/archboard/v1`, com erros em `problem+json` |
| `archboard-mqtt` | Conector MQTT para datasets de tempo real (opcional) |
| `archboard-assistant` | Assistente de IA padrão sobre uma API compatível com a da OpenAI (opcional) |
| `archboard-spring-boot-starter` | Autoconfiguração do modo embarcado |
| `archboard-archbase` | Adaptadores para produtos sobre o Archbase |
| `archboard-server` | O modo serviço, distribuído como imagem Docker |
| `@archbase/archboard-react` | Editor, visualizador, widgets e cliente da API |
