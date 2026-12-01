#!/usr/bin/env bash
# Gera web/archboard-react/src/icones/imagens.ts a partir dos originais de docs/marca/icones (128 px):
# cada ícone reduzido a 48 px (nitidez de 2x a 24 px) e embutido como data URI, para o pacote não depender
# de arquivos servidos pelo hospedeiro. Usa o sips do macOS. Rodar de novo ao trocar ou incluir um ícone.
set -euo pipefail
raiz="$(cd "$(dirname "$0")/.." && pwd)"
orig="$raiz/docs/marca/icones"
destino="$raiz/web/archboard-react/src/icones/imagens.ts"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
{
  echo "// Gerado por scripts/gerar-icones.sh a partir de docs/marca/icones. Não editar à mão."
  echo "// Uma exportação por ícone: o build do hospedeiro descarta os que o pacote não usa."
  for f in "$orig"/*.png; do
    nome="$(basename "$f" .png)"
    # exportar-imagem -> exportarImagem
    ident="$(echo "$nome" | awk -F- '{ s=$1; for (i=2; i<=NF; i++) s=s toupper(substr($i,1,1)) substr($i,2); print s }')"
    sips -Z 48 "$f" --out "$tmp/$nome.png" >/dev/null
    echo "export const $ident = 'data:image/png;base64,$(base64 < "$tmp/$nome.png" | tr -d '\n')';"
  done
} > "$destino"
echo "gerado: $destino ($(wc -c < "$destino") bytes)"

# Ícones da biblioteca de componentes (docs/marca/icones-widgets, 256 px): 112 px (2x a 56 px), num mapa por
# tipo de widget, porque a biblioteca mostra todos; mais os das abas Datasets e Variáveis.
orig2="$raiz/docs/marca/icones-widgets"
destino2="$raiz/web/archboard-react/src/icones/widgets.ts"
{
  echo "// Gerado por scripts/gerar-icones.sh a partir de docs/marca/icones-widgets. Não editar à mão."
  echo "/** Ícone de cada tipo de widget do catálogo, e das abas datasets e variables, em data URI de 112 px. */"
  echo "export const WIDGET_ICONS: Readonly<Record<string, string>> = {"
  for f in "$orig2"/*.png; do
    nome="$(basename "$f" .png)"
    sips -Z 112 "$f" --out "$tmp/w-$nome.png" >/dev/null
    echo "  '$nome': 'data:image/png;base64,$(base64 < "$tmp/w-$nome.png" | tr -d '\n')',"
  done
  echo "};"
} > "$destino2"
echo "gerado: $destino2 ($(wc -c < "$destino2") bytes)"
