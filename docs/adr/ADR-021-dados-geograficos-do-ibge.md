# ADR-021 — Dados geográficos públicos do IBGE no pacote React

- **Status:** Aceito
- **Data:** 2026-11-30
- **Decisor:** Edson Martins

## Contexto

O ADR-015 diz que os recortes de UF e de município do Brasil vêm de fábrica, e a RFC-003 (seção 4.1) diz que o recorte de UF é embutido no pacote React, simplificado da malha do IBGE, depois de conferida a licença dos dados.

A política de licenças (CONSTITUTION, ADR-010) trata de software: MIT, Apache-2.0 e BSD. As malhas territoriais do IBGE são dados públicos sem licença explícita (nem Creative Commons) [confirmado na página de malhas do IBGE em 30/11/2026]. O "Leia-me" da Malha Municipal Digital 2022, o mais recente publicado no FTP do IBGE (as pastas de 2023 a 2025 não trazem o documento), descreve limitações de uso e isenção de responsabilidade e não restringe a redistribuição [confirmado]:

- os limites são aproximados e não são a malha oficial da divisão político-administrativa;
- o IBGE reconhece o uso da malha como referência da divisão político-administrativa para fins diversos, com as limitações informadas;
- o IBGE não se responsabiliza pelo uso para finalidade diferente da compilação de dados estatísticos.

## Decisão

1. **Dados públicos do IBGE entram no pacote com crédito.** A exceção vale só para dados geográficos publicados pelo IBGE, não para software.
2. **Recorte de UF embutido:** a malha de UF da API de malhas do IBGE (v4, `qualidade=minima`, GeoJSON), obtida em 30/11/2026, gravada sem alteração de geometria em `web/archboard-react/src/widgets/mapa/br-uf.json`. A API não informa o ano da malha; a área do país nos metadados é 8.509.360,85 km² [confirmado]. O script `web/archboard-react/scripts/gerar-mapa-uf.mjs` confere e grava o arquivo baixado.
3. **Crédito visível.** O widget `choropleth-br` mostra "Fonte: IBGE" junto do mapa, e o crédito está em `THIRD_PARTY.md` e no `NOTICE` do pacote, com o aviso de que os limites são aproximados.
4. **Municípios** chegam pela propriedade `geojson` do provider (chave `br-municipios`), informada pelo hospedeiro, até existir o registro de GeoJSON no servidor (ADR-015). O pacote não embute a malha municipal.

## Consequências

- O mapa de UF funciona sem configuração; o pacote cresce cerca de 106 KB (sem compressão).
- O uso no ArchBoard é visualização de dados estatísticos, dentro do que o IBGE reconhece.
- Atualizar a malha é baixar de novo e rodar o script, por pacote de mudança.

## Alternativas consideradas

| Alternativa | Motivo da recusa |
| --- | --- |
| Não embutir nenhum recorte; o hospedeiro informa todos | Contraria o ADR-015 ("vêm de fábrica") |
| Arquivo oficial versionado (`BR_UF_2025.zip`, shapefile) simplificado no build | Exige ferramenta de conversão e simplificação; a API já entrega a malha simplificada |

## Adendo de 08/12/2026 — Recorte de UF no pacote Flutter

O ADR-014 manda o `archboard_flutter` desenhar o mapa coroplético "a partir do GeoJSON registrado" (tarefa 3.6 do `add-flutter-renderer`). A decisão 2 acima embute o recorte de UF só no pacote React. Este adendo propõe estender a decisão ao pacote Flutter, publicado no pub.dev:

1. **O mesmo arquivo, sem alteração.** `web/archboard-react/src/widgets/mapa/br-uf.json` é copiado byte a byte para `flutter/archboard_flutter/assets/br-uf.json` e declarado como asset do pacote. O CI confere que as duas cópias são idênticas; atualizar a malha continua sendo um pacote de mudança, e passa a atualizar as duas.
2. **Crédito visível**, como no web: o widget `choropleth-br` nativo mostra "Fonte: IBGE" (`widget.mapa.fonte`), e o crédito entra no `NOTICE` e na seção Flutter do `THIRD_PARTY.md`, com o aviso de que os limites são aproximados.
3. **Municípios** chegam como no web, pelo parâmetro `maps.geojson` da RFC-005: o `ArchBoardViewer` recebe `geojson` (identificador → GeoJSON já decodificado), com a chave `br-municipios`, informado pelo app. O pacote não embute a malha municipal.
4. **Desenho próprio**, sem dependência nova: os polígonos são desenhados com `CustomPainter` (projeção equirretangular com correção pelo cosseno da latitude média), e o toque usa o mesmo teste de ponto em polígono do desenho.

Consequência: o pacote Flutter cresce cerca de 106 KB. Alternativa recusada: não embutir e exigir que o app informe também o recorte de UF, o que contraria o ADR-015 ("vêm de fábrica") e deixaria o mapa do web e o do app com comportamentos diferentes. Decisão do decisor em 08/12/2026, aprovada no merge do PR #160 [confirmado]. Implementado na tarefa 3.6; a conferência das duas cópias é o teste `test/visualizador/mapa_test.dart` do pacote Flutter, que roda no CI.
