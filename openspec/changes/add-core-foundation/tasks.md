# Tasks: add-core-foundation

## 1. Estrutura

- [ ] 1.1 Criar o repositório único `archboard` com a estrutura do ADR-013 e o projeto Maven com os cinco módulos
- [ ] 1.2 Regra de build que falha se `core`, `jpa` ou `rest` importarem Archbase, ou se `core` importar Spring
- [ ] 1.3 Auditoria de licenças no CI e arquivo `THIRD_PARTY.md`

## 2. Modelo

- [ ] 2.1 Escrever o JSON Schema do painel, versão 1
- [ ] 2.2 Gerar classes Java e tipos TypeScript a partir do esquema
- [ ] 2.3 Validador de painel no núcleo, com erros por caminho JSON
- [ ] 2.4 Infraestrutura de migração de formato, com preservação de campos desconhecidos

## 3. Extensão e persistência

- [ ] 3.1 Interfaces de extensão e records `Scope`, `RequestContext`, `ResourceRef`
- [ ] 3.2 Entidades e migrações no schema `archboard`, com `tenant_id` em todas as tabelas
- [ ] 3.3 `DashboardStore` por JPA: rascunho, versões, publicações, destinos
- [ ] 3.4 `PermissionEvaluator` por papéis e `AuditSink` em tabela
- [ ] 3.5 Autoconfiguração que não sobe sem `ScopeResolver`
- [ ] 3.6 Adaptadores do módulo `archboard-archbase`

## 4. Dados

- [ ] 4.1 Modelo e validação de definição de dataset
- [ ] 4.2 Executor `sql`: parser, instrução única, bind, somente leitura, limites
- [ ] 4.3 Executor `provider` e registro de beans `DatasetProvider`
- [ ] 4.4 Executor `static`
- [ ] 4.5 Injeção de parâmetros reservados e variáveis de sessão do PostgreSQL
- [ ] 4.6 Chamada `POST /data` com os sete passos da RFC-002
- [ ] 4.7 Cache com execução compartilhada para chamadas iguais simultâneas

## 5. Configuração

- [ ] 5.1 Catálogo de parâmetros com chave, tipo, padrão, faixa e nível (RFC-005)
- [ ] 5.2 `SettingsProvider` com implementação em tabela `tenant_setting`, cache curto e evento de alteração
- [ ] 5.3 Resolução painel, tenant, instalação, com tetos
- [ ] 5.4 Endpoints `GET /settings` e `PUT /settings/{chave}`
- [ ] 5.5 Teste de arquitetura: nenhuma invariante de segurança no catálogo; nenhuma leitura de propriedade fora do catálogo

## 6. API

- [ ] 6.1 Endpoints de painéis, versões e publicações
- [ ] 6.2 Endpoints de datasets e conexões
- [ ] 6.3 Erros em `application/problem+json` com `code` estável

## 7. Testes

- [ ] 7.1 Suíte de contrato para cada interface de extensão
- [ ] 7.2 Testes de isolamento entre dois tenants com Testcontainers
- [ ] 7.3 Testes de escopo por usuário (carteira do vendedor)
- [ ] 7.4 Testes de recusa: parâmetro reservado, dataset não referenciado, segunda instrução SQL
- [ ] 7.5 Aplicação de exemplo embarcando o starter
