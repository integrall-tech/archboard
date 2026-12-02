#!/usr/bin/env python3
"""Falha se o build Java usa dependência que não está registrada em THIRD_PARTY.md (ADR-010, ADR-017).

Uso, a partir da raiz do repositório:
    mvn -f java/pom.xml org.codehaus.mojo:license-maven-plugin:2.10.0:aggregate-add-third-party
    python3 scripts/verificar-third-party.py java/target/generated-sources/license/THIRD-PARTY.txt

Registrar exige ler o LICENSE da dependência; por isso o script não registra nada sozinho.
"""
import re
import sys
from pathlib import Path

PROPRIO = "tech.integrall.archboard:"


def main() -> int:
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    gerado = Path(sys.argv[1]).read_text(encoding="utf-8")
    registro = Path("THIRD_PARTY.md").read_text(encoding="utf-8")

    usadas = set()
    for linha in gerado.splitlines():
        m = re.search(r"\(([\w.\-]+):([\w.\-]+):([\w.\-]+) - ", linha)
        if m and not linha.strip().startswith("Lists of"):
            coord = f"{m.group(1)}:{m.group(2)}"
            if not coord.startswith(PROPRIO):
                usadas.add((coord, m.group(3)))
    if not usadas:
        print("Nenhuma dependência encontrada no relatório; confira o caminho.")
        return 2

    faltando = []
    for coord, versao in sorted(usadas):
        # A mesma dependência pode ter uma linha por versão (produção e teste, por exemplo).
        if not any(f"`{coord}`" in l and f"| {versao} |" in l for l in registro.splitlines()):
            faltando.append(f"{coord}:{versao}")

    if faltando:
        print("Dependências sem registro em THIRD_PARTY.md (ou com versão diferente):")
        for f in faltando:
            print(f"  - {f}")
        print("Confira o LICENSE de cada uma e registre antes de seguir.")
        return 1
    print(f"THIRD_PARTY.md cobre as {len(usadas)} dependências do build.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
