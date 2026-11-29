# Tasks: add-core-foundation

Ordem de execução aprovada em 28/11/2026: grupos 1, 2, 3 (sem 3.6), 5, 4, 6, 7 e, por fim, 3.6. O grupo 5 vem antes do 4 porque os limites efetivos dos datasets são lidos do catálogo.

## 1. Estrutura

- [x] 1.1 Criar o repositório único `archboard` com a estrutura do ADR-013 e o projeto Maven com os cinco módulos (`archboard-archbase` é criado na 3.6)
- [x] 1.2 Regra de build que falha se `core`, `jpa` ou `rest` importarem Archbase, ou se `core` importar Spring
- [x] 1.3 Auditoria de licenças no CI e arquivo `THIRD_PARTY.md`

## 2. Modelo

- [x] 2.1 Escrever o JSON Schema do painel, versão 1
- [x] 2.2 Gerar classes Java e tipos TypeScript (em `schema/generated/ts`) a partir do esquema; o CI falha se o gerado estiver desatualizado
- [x] 2.3 Validador de painel no núcleo pelo modelo tipado, com erros por caminho JSON (ADR-016)
- [x] 2.5 Teste de concordância entre o validador e o JSON Schema, com networknt em escopo de teste
- [x] 2.4 Infraestrutura de migração de formato, com preservação de campos desconhecidos

## 3. Extensão e persistência

- [x] 3.1 Interfaces de extensão e records `Scope`, `RequestContext`, `ResourceRef` (as de dados, configuração e segredos entram com os grupos 4 e 5)
- [x] 3.2 Entidades e migrações no schema `archboard`, com `tenant_id` em todas as tabelas (`tenant_setting`, `dataset`, `connection` e `platform_dataset` entram por migrações dos grupos 4 e 5)
- [x] 3.3 `DashboardStore` por JPA: rascunho, versões, publicações, destinos
- [x] 3.4 `PermissionEvaluator` por papéis e `AuditSink` em tabela
- [x] 3.5 Autoconfiguração que não sobe sem `ScopeResolver`
- [x] 3.6 Adaptadores do módulo `archboard-archbase`: `ScopeResolver` pelo usuário autenticado, `PermissionEvaluator` pelo modelo de permissões do Archbase e recusas na trilha de segurança dele (ADR-003, revisão de 29/11/2026)

## 4. Dados

- [x] 4.1 Modelo e validação de definição de dataset
- [x] 4.2 Executor `sql`: analisador léxico por dialeto, instrução única, bind, transação somente leitura, limite efetivo
- [x] 4.8 Inspeção de privilégios no cadastro de conexão PostgreSQL (`data.require-readonly-user`)
- [x] 4.9 Escopo por atributo: recusa sem o atributo, `bypassRoles`, lista como array ou `IN`
- [x] 4.10 Tabela `platform_dataset`, papel `PLATFORM_ADMIN` e busca tenant → plataforma
- [x] 4.11 `SecretCipher` com AES-GCM, chave por variável de ambiente e identificador de chave
- [x] 4.12 Pool por conexão de dataset, conforme `archboard.data.pool.*`
- [x] 4.3 Executor `provider` e registro de beans `DatasetProvider`
- [x] 4.4 Executor `static`
- [x] 4.5 Injeção de parâmetros reservados e variáveis de sessão do PostgreSQL
- [x] 4.6 Chamada `POST /data` com os sete passos da RFC-002
- [x] 4.7 Cache com execução compartilhada para chamadas iguais simultâneas

## 5. Configuração

- [x] 5.1 Catálogo de parâmetros com chave, tipo, padrão, faixa e nível (RFC-005)
- [x] 5.2 `SettingsProvider` com implementação em tabela `tenant_setting`, cache curto e evento de alteração
- [x] 5.3 Resolução painel, tenant, `tenant-defaults` da instalação, catálogo, com tetos
- [x] 5.4 Endpoints `GET /settings` e `PUT /settings/{chave}`
- [x] 5.5 Teste de arquitetura: nenhuma invariante de segurança no catálogo; nenhuma leitura de propriedade fora do catálogo

## 6. API

- [x] 6.1 Endpoints de painéis, versões e publicações
- [x] 6.2 Endpoints de datasets e conexões
- [x] 6.3 Erros em `application/problem+json` com `code` estável, extensões com os valores e texto por `Accept-Language`

## 7. Testes

- [x] 7.1 Suíte de contrato para cada interface de extensão (`AssetStore` e `DesignAssistant` entram com os pacotes que as criam)
- [x] 7.2 Testes de isolamento entre dois tenants com Testcontainers
- [x] 7.3 Testes de escopo por usuário (carteira do vendedor)
- [x] 7.4 Testes de recusa: parâmetro reservado, dataset não referenciado, segunda instrução SQL, usuário sem atributo de escopo, escrita em transação somente leitura, conexão com privilégio de escrita
- [x] 7.6 Testes do analisador léxico: comentários, literais, dollar-quoting e tentativas de escape
- [x] 7.5 Aplicação de exemplo embarcando o starter, com `ScopeResolver` de tokens fixos só em `examples/`
