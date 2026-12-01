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
