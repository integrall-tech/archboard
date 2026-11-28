# Constituição do projeto ArchBoard

Regras que valem para todo o código e toda a especificação. Um pacote de mudança que contrarie uma delas precisa antes de um ADR que a altere.

## Princípios

1. **Especificação primeiro.** Nenhuma funcionalidade é implementada sem pacote OpenSpec aprovado. Decisão de arquitetura vira ADR numerado.
2. **Protótipo é contrato de tela.** Mudança de tela começa pelo protótipo e pelo contrato de telas.
3. **Proveniência.** Afirmação técnica em documento leva `[confirmado]` ou `[inferência]`.
4. **Código próprio.** Nada do DataVisool ou de outro projeto de licença restritiva entra no repositório.
5. **O que varia é configuração.** Diferença entre instalações, tenants ou painéis vira parâmetro do catálogo, com padrão. As invariantes abaixo não têm parâmetro.

## Invariantes de segurança

1. Todo dado de tenant é isolado por tenant, no armazenamento e na execução de datasets. Toda tabela de tenant tem `tenant_id NOT NULL`. Recursos da plataforma ficam em tabelas próprias, sem `tenant_id` e sem dados de tenant, gravadas só por `PLATFORM_ADMIN`.
2. O escopo de tenant e de usuário vem do servidor. O cliente nunca o informa.
3. O navegador nunca envia SQL, URL ou credencial.
4. Segredos não saem do servidor: nem em API, nem em pacote, nem em log.
5. Painéis não executam JavaScript fornecido por autores.
6. A IA propõe; só uma pessoa aplica.
7. Dados de tenant não vão a serviços externos sem opção explícita do tenant (LGPD).
8. Datasets nunca escrevem no banco de origem: a execução é somente leitura e o núcleo não cria objetos nele.

## Invariantes de arquitetura

1. `archboard-core` depende só do JDK e de uma biblioteca de JSON.
2. Regra de negócio vive no núcleo. Starter e servidor só configuram.
3. A API é a mesma nos modos embarcado e serviço.
4. O formato do painel é versionado, com migração para toda mudança incompatível.
5. O frontend web e o pacote Flutter não usam estado global.
6. Dependências têm licença permissiva, conferida e registrada.

## Qualidade

1. Cada interface de extensão tem suíte de contrato.
2. Todo pacote traz testes de isolamento quando toca dados.
3. Interface sem texto fixo no código; idiomas pela configuração.
4. Navegação por teclado e contraste AA no editor e no visualizador.
5. A semântica das expressões é a mesma em TypeScript, Java e Dart, garantida por suíte de conformidade.
