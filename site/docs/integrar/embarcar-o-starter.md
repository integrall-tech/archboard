---
title: Embarcar o starter
---

# Embarcar o starter

O modo embarcado coloca o ArchBoard dentro de um produto Spring Boot 4 (Java 17 ou mais novo). A biblioteca não escolhe servidor web; o modo serviço e o exemplo usam Jetty, como o VendaX (ADR-030). O produto fornece o banco, a identidade e, se quiser, datasets em Java.

## 1. Dependências

```xml
<dependency>
  <groupId>tech.integrall.archboard</groupId>
  <artifactId>archboard-spring-boot-starter</artifactId>
  <version>0.8.0</version>
</dependency>
<!-- Opcionais -->
<dependency>
  <groupId>tech.integrall.archboard</groupId>
  <artifactId>archboard-mqtt</artifactId>       <!-- tempo real por MQTT -->
  <version>0.8.0</version>
</dependency>
<dependency>
  <groupId>tech.integrall.archboard</groupId>
  <artifactId>archboard-assistant</artifactId>  <!-- assistente de IA padrão -->
  <version>0.8.0</version>
</dependency>
```

Com um `DataSource` no contexto, o starter cria o schema `archboard` e roda as migrações dele na subida, sem tocar nas tabelas do produto.

## 2. Quem é o usuário: `ScopeResolver`

O starter não sobe sem um `ScopeResolver`: o produto diz quem é o usuário da requisição, a partir do próprio mecanismo de autenticação. O escopo vem só do servidor; tenant vindo do navegador é ignorado.

```java
@Component
public class EscopoDoProduto implements ScopeResolver {

    @Override
    public Scope resolve(RequestContext request) {
        Usuario u = autenticacao.usuarioDa(request.header("authorization").orElseThrow(UnauthenticatedException::new));
        return new Scope(u.empresa(), u.login(), u.papeisNoArchBoard(), Map.of("vendedorId", u.codigoVendedor()));
    }
}
```

## 3. Telas no frontend

```bash
npm install @archbase/archboard-react @mantine/core @mantine/hooks react react-dom
```

```tsx
import '@mantine/core/styles.css';
import { MantineProvider } from '@mantine/core';
import { ArchBoardProvider, DashboardViewer, builtinWidgets } from '@archbase/archboard-react';

<MantineProvider>
  <ArchBoardProvider baseUrl="/api/archboard/v1" getToken={() => auth.token()} locale="pt-BR" widgets={builtinWidgets}>
    <DashboardViewer slot="home.gestor" />
  </ArchBoardProvider>
</MantineProvider>
```

O pacote exporta também o `DashboardEditor`, a `DashboardList`, o `DatasetCatalog`, a `TemplateGallery`, os `TenantSettings`, o `UserRoles` e o `DashboardDisplay` (telão por link).

## 4. Parâmetros

Tudo o que varia fica no catálogo de parâmetros, com o prefixo `archboard.` no `application.yml` (por instalação) ou na tela de parâmetros (por tenant). Exemplos: `archboard.schema`, `archboard.api-path`, `archboard.assets.max-size`, `archboard.packages.max-size`.

## Pontos de extensão

| Interface | Para quê |
| --- | --- |
| `ScopeResolver` | Identidade e escopo (obrigatória) |
| `DatasetProvider` | Datasets escritos em Java no produto |
| `ConnectionRegistry` | Conexões do produto para datasets SQL |
| `DesignAssistant` | Assistente de IA próprio do produto |
| `TemplateProvider` | Templates do produto (ou arquivos `archboard/templates/*.json`) |
| Lojas (`DashboardStore`, `AssetStore`, `TemplateStore`, `PackageImportStore`...) | Armazenamento próprio, no lugar do JPA |

Cada interface tem uma suíte de contrato no `archboard-core` (classificador `tests`) para conferir a implementação do produto.
