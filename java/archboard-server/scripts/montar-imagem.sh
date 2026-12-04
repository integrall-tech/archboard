#!/bin/sh
# Monta a imagem do modo serviço (ADR-027, item 4) a partir dos artefatos já construídos:
#   - java/archboard-server/target/archboard-server.jar  (mvn -f java/pom.xml -pl archboard-server -am package)
#   - web/archboard-web/dist                              (npm run build em web/archboard-react e web/archboard-web)
# Uso, a partir de java/archboard-server: sh scripts/montar-imagem.sh <tag> [<tag>...]
set -e
[ $# -ge 1 ] || { echo "uso: sh scripts/montar-imagem.sh <tag> [<tag>...]" >&2; exit 2; }
RAIZ=$(cd ../.. && pwd)
CTX=target/imagem
rm -rf "$CTX" && mkdir -p "$CTX"
[ -f target/archboard-server.jar ] || { echo "falta target/archboard-server.jar" >&2; exit 1; }
[ -f "$RAIZ/web/archboard-web/dist/index.html" ] || { echo "falta web/archboard-web/dist" >&2; exit 1; }
cp target/archboard-server.jar Dockerfile "$CTX/"
cp -R "$RAIZ/web/archboard-web/dist" "$CTX/web"
cp "$RAIZ/LICENSE" "$RAIZ/NOTICE" "$RAIZ/THIRD_PARTY.md" "$CTX/"
TAGS=""
for t in "$@"; do TAGS="$TAGS -t $t"; done
# shellcheck disable=SC2086
docker build $TAGS "$CTX"
