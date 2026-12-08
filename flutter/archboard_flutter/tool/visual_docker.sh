#!/bin/sh
# Teste de imagem dos widgets (tarefa 7.1) no Linux, como o job "Visualizador Flutter" do CI, numa imagem com o mesmo
# Flutter do CI (ghcr.io/cirruslabs/flutter, ferramenta só de build, ADR-018). Copia para dentro do contêiner só o
# necessário e traz de volta as imagens de referência e as falhas. Não monta pastas do host (o Docker do colima não
# enxerga o repositório).
# Uso, em flutter/archboard_flutter: sh tool/visual_docker.sh [--update-goldens]
set -e
VERSAO=$(grep -E 'flutter-version:' ../../.github/workflows/ci.yml | head -1 | awk '{print $2}')
RAIZ=$(cd ../.. && pwd)
NOME="archboard-visual-flutter-$$"
docker create --name "$NOME" -w /work/flutter/archboard_flutter "ghcr.io/cirruslabs/flutter:$VERSAO" \
  sh -c "flutter pub get >/dev/null && flutter test test/visual $*" >/dev/null
trap 'docker rm -f "$NOME" >/dev/null 2>&1' EXIT
# No macOS (bsdtar), sem atributos estendidos: o Docker não os aceita.
XATTR=""
tar --version 2>/dev/null | grep -q bsdtar && XATTR="--no-xattrs --no-mac-metadata"
COPYFILE_DISABLE=1 tar $XATTR -C "$RAIZ" -cf - --exclude build --exclude .dart_tool --exclude example \
  flutter/archboard_flutter prototype/fixtures.json | docker cp - "$NOME":/work
STATUS=0
docker start -a "$NOME" || STATUS=$?
rm -rf test/visual/goldens test/visual/failures
docker cp "$NOME":/work/flutter/archboard_flutter/test/visual/goldens test/visual/goldens 2>/dev/null || true
docker cp "$NOME":/work/flutter/archboard_flutter/test/visual/failures test/visual/failures 2>/dev/null || true
exit $STATUS
