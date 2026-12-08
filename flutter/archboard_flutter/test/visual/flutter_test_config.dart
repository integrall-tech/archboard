// Comparador do teste de imagem (tarefa 7.1): aceita até 0,5% de pixels diferentes, como o `maxDiffPixels` do teste
// visual do web. As referências são geradas no Linux arm64 (Docker, tool/visual_docker.sh) e comparadas no Linux x64
// do CI: o mesmo Flutter, com arredondamentos de antisserrilhado que podem variar entre arquiteturas.
import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter_test/flutter_test.dart';

/// Fração de pixels diferentes aceita.
const toleranciaDaImagem = 0.005;

Future<void> testExecutable(FutureOr<void> Function() testMain) async {
  final atual = goldenFileComparator;
  if (atual is LocalFileComparator) goldenFileComparator = _ComTolerancia(atual.basedir.resolve('x.dart'));
  await testMain();
}

class _ComTolerancia extends LocalFileComparator {
  _ComTolerancia(super.testFile);

  @override
  Future<bool> compare(Uint8List imagem, Uri golden) async {
    final r = await GoldenFileComparator.compareLists(imagem, await getGoldenBytes(golden));
    if (r.passed || r.diffPercent <= toleranciaDaImagem) {
      r.dispose();
      return true;
    }
    final erro = await generateFailureOutput(r, golden, basedir);
    r.dispose();
    throw FlutterError(erro);
  }
}
