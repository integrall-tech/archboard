#!/bin/sh
# Teste visual (tarefa 6.1) na mesma imagem do Playwright usada pelo job "Teste visual" do CI.
# Copia para dentro do contêiner só o necessário (sem node_modules), instala as dependências do
# Linux lá dentro e traz de volta as imagens de referência e o resultado. Não monta pastas do host.
# Uso: npm run e2e:visual:docker [-- --update-snapshots]
set -e
VERSAO=$(node -p "require('./package.json').devDependencies['@playwright/test']")
RAIZ=$(cd ../.. && pwd)
NOME="archboard-visual-$$"
docker create --name "$NOME" --ipc=host -w /work/web/archboard-react "mcr.microsoft.com/playwright:v$VERSAO-noble" \
  sh -c "npm ci --ignore-scripts --no-audit --no-fund && npm run tipos && npx playwright test --project=visual $*" >/dev/null
trap 'docker rm -f "$NOME" >/dev/null 2>&1' EXIT
# No macOS (bsdtar), sem atributos estendidos: o Docker não os aceita.
XATTR=""
tar --version 2>/dev/null | grep -q bsdtar && XATTR="--no-xattrs --no-mac-metadata"
COPYFILE_DISABLE=1 tar $XATTR -C "$RAIZ" -cf - --exclude node_modules --exclude dist --exclude test-results --exclude playwright-report \
  web/archboard-react prototype/fixtures.json schema/generated/ts schema/plataformas | docker cp - "$NOME":/work
STATUS=0
docker start -a "$NOME" || STATUS=$?
rm -rf e2e/visual/__screenshots__ test-results
docker cp "$NOME":/work/web/archboard-react/e2e/visual/__screenshots__ e2e/visual/__screenshots__ 2>/dev/null || true
docker cp "$NOME":/work/web/archboard-react/test-results test-results 2>/dev/null || true
exit $STATUS
