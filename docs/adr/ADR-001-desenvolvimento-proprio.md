# ADR-001 — Desenvolvimento próprio sobre bibliotecas permissivas

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

Precisamos de um editor de painéis de indicadores dentro do VendaX e de outros produtos. Avaliamos plataformas prontas e o projeto DataVisool.

- DataEase: núcleo GPLv3; embedding, permissão por linha, SSO e white-label só nas edições pagas, licenciadas por instância de cliente final. [confirmado]
- Metabase e Grafana: AGPL, com embedding sério e white-label pagos. [confirmado]
- Apache Superset: Apache-2.0 com embedding gratuito, mas backend Python e dados presos a SQL. [confirmado]
- DataVisool (antigo LightChaser): licença própria "DataVisool License 1.0", source-available, que proíbe integrar o software a produto oferecido a terceiros e proíbe remover a marca. [confirmado]

## Decisão

Construir o editor como produto próprio, usando apenas bibliotecas de licença permissiva (MIT, Apache-2.0, BSD).

O DataVisool é referência conceitual de produto. Nenhum código, estilo, ícone, texto ou recurso do repositório dele entra no nosso. A implementação parte das RFCs e dos pacotes OpenSpec deste repositório.

## Consequências

- Sem custo de licença por usuário, tenant ou instância, e sem risco de copyleft num SaaS fechado.
- Controle total de UX, tema, idioma e modelo de segurança.
- Maior esforço inicial: tudo o que uma plataforma pronta já traria precisa ser construído.
- Toda dependência nova passa por conferência do arquivo LICENSE antes de entrar (ver ADR-010).

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Embutir DataEase | Recursos necessários são pagos e licenciados por instância |
| Embutir Superset | Stack Python, iframe, datasets só SQL |
| Licença comercial do DataVisool | Ainda faltariam multi-tenant, pt-BR e white-label |
