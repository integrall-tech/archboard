---
title: Templates e pacotes
---

# Templates e pacotes

## Templates

Um template é um painel sem tenant. Há os **do produto**, entregues junto com o produto, e os **do tenant**, salvos a partir de um painel pelo editor. A galeria mostra, para cada um, o modo, o número de widgets e quantos datasets faltam no seu tenant.

![Templates e pacotes](/img/telas/templates-e-pacotes.png)

Aplicar cria um painel novo e mostra quais datasets já existem e quais faltam. Os widgets dos datasets que faltam ficam sem dados até o dataset ser criado; a publicação só é aceita com todos.

## Pacotes

Um pacote é um ZIP para levar painéis entre ambientes (por exemplo, de homologação para produção). Leva os rascunhos, as definições de dataset do tenant que eles usam e as imagens. **Não leva** conexões, senhas, publicações nem dados.

```mermaid
sequenceDiagram
  autonumber
  actor U as Administrador
  participant T as Tela de pacotes
  participant S as Servidor
  U->>T: escolhe o arquivo .zip
  T->>S: POST /packages/analyze (o ZIP)
  S->>S: leitura segura: tamanho, entradas,<br/>compressão, caminhos, tipos
  S-->>T: relatório (nada gravado)
  U->>T: escolhe por painel: criar, cópia, substituir, ignorar
  T->>S: POST /packages/import (o mesmo ZIP + escolhas)
  S->>S: analisa de novo e grava tudo ou nada
  S-->>T: resultado
```

![Relatório de importação](/img/telas/relatorio-de-importacao.png)

- **Ids preservados:** importar o mesmo pacote de novo mostra os painéis como conflito, e não como novos.
- **Arquivos:** o mesmo conteúdo é reaproveitado; um arquivo com o mesmo id e outro conteúdo ganha id novo, e as imagens dos painéis passam a apontar para ele.
- **Tudo ou nada:** se um item falha, nada do pacote é gravado.
- **Recusa de pacote suspeito:** caminhos fora das pastas do pacote, compressão excessiva, SVG ou tipo desconhecido recusam o pacote inteiro.
