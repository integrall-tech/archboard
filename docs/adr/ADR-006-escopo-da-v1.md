# ADR-006 — Escopo da v1

- **Status:** Aceito
- **Data:** 2026-11-28
- **Decisor:** Edson Martins

## Contexto

O DataVisool tem capacidades além de montar telas: interações por blueprint, IA no designer, fontes em tempo real, templates e pacotes. Foi preciso decidir quais entram na primeira versão.

## Decisão

Entram na v1:

- interações por blueprint, além de variáveis e filtros globais;
- assistente de IA no designer;
- fontes em tempo real (WebSocket e MQTT);
- templates e importação/exportação de pacotes.

Revisão de 28/11/2026, segunda rodada. Também entram na v1:

- renderizador nativo em Flutter para o visualizador (ADR-014);
- exportação do painel como imagem, ligada por configuração (ADR-015).

Ficam fora do núcleo da v1 [decidido]:

- componentes 3D, vídeo ao vivo e mapas com camadas GIS: entram depois como pacotes de widgets opcionais, pelo contrato de widget, sem mudar o núcleo;
- SQL livre digitado pelo usuário final: não existe; quem pode criar datasets é configuração por tenant (ADR-015);
- exportação em PDF, exportação agendada e alertas por limite (revisto em 21/12/2026 pelo ADR-031: o envio agendado entra, em imagem ou PDF; a exportação manual em PDF e os alertas continuam fora);
- editor de painéis em Flutter: o app só exibe;
- compatibilidade com pacotes do DataVisool ou do LightChaser.

## Consequências

- A v1 é grande. A entrega é fatiada em nove pacotes OpenSpec, com dados e segurança primeiro.
- Cada fatia deve ser utilizável sozinha: a fase 2 já mostra um painel real.
- Os itens fora da v1 não podem ser inviabilizados pelo formato do painel (ver ADR-012).
