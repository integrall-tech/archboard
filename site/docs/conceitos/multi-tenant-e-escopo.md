---
title: Multi-tenant e escopo
---

# Multi-tenant e escopo

Toda requisição ao ArchBoard tem um **escopo**: o tenant, o usuário, os papéis e os atributos que limitam os dados (por exemplo, a filial ou o código do vendedor). O escopo **sempre vem do servidor**: no modo embarcado, do `ScopeResolver` do produto; no modo serviço, do JWT validado. O navegador nunca escolhe o próprio tenant.

```mermaid
sequenceDiagram
  autonumber
  participant N as Navegador
  participant API as API do ArchBoard
  participant SR as ScopeResolver
  participant C as Núcleo
  participant D as Fonte de dados
  N->>API: POST /data (painel, widget, parâmetros) + token
  API->>SR: quem é? (cabeçalhos da requisição)
  SR-->>API: Scope(tenant, usuário, papéis, atributos)
  API->>C: consultar dataset com o escopo
  C->>C: confere permissão e se o widget pertence à publicação
  C->>D: consulta com o filtro de tenant e de atributos
  D-->>C: linhas só do escopo
  C-->>API: dados + campos
  API-->>N: resposta, sem SQL nem endereço da fonte
```

## Invariantes

Estas regras não têm parâmetro para desligar:

- **Isolamento por tenant:** toda tabela começa pela chave do tenant, e toda leitura é filtrada por ele.
- **Escopo vindo do servidor:** cabeçalho ou parâmetro com tenant, vindo do navegador, é ignorado.
- **Navegador sem SQL, URL ou credencial:** o navegador pede dados por painel, widget e dataset; a consulta e a conexão ficam no servidor.
- **Segredos não saem do servidor:** senhas de conexão são cifradas e nunca voltam na API.
- **Painéis sem JavaScript de autor:** o texto rico é Markdown restrito; interações são do blueprint, com uma linguagem de expressões própria e limitada.
- **IA só propõe:** nada do assistente entra no painel sem o autor aceitar.
- **Datasets não escrevem:** a conexão de um dataset SQL é conferida e recusada se o usuário tiver privilégio de escrita.

## Papéis

| Papel | O que permite |
| --- | --- |
| `DASH_VIEWER` | Ver os painéis publicados para o usuário |
| `DASH_AUTHOR` | Criar e editar painéis e templates; ver rascunhos |
| `DASH_PUBLISHER` | Tudo do autor, mais publicar e criar links de telão |
| `DATASET_ADMIN` | Criar e alterar datasets e conexões do tenant |
| `DASH_ADMIN` | Administrar o tenant: parâmetros, pacotes e exclusão de templates |
| `PLATFORM_ADMIN` | Datasets da plataforma, que valem para todos os tenants |

Os usuários e os papéis vêm do produto ou do provedor de identidade; o ArchBoard não os cadastra. A tela **Usuários e papéis** mostra o que o servidor resolveu para quem está usando:

![Usuários e papéis](/img/telas/usuarios-e-papeis.png)
