/// Tema do painel no app (tarefa 2.7; RFC-003, seção 6): esquema do painel ou herdado do app, paleta categórica e
/// tokens tirados do `ThemeData` do app, como o web tira do Mantine do hospedeiro (ADR-020).
library;

import 'package:flutter/material.dart';

import '../modelo/painel.g.dart';

/// Paletas embutidas, as mesmas cores do web (contraste de pelo menos 3:1 com o fundo de cada esquema).
const paletasEmbutidas = <String, ({List<String> claro, List<String> escuro})>{
  'default': (
    claro: ['#1d6fb8', '#d1550f', '#2f8a4a', '#8e3fb0', '#c2285f', '#0f7c8a', '#9a6200', '#5446c9', '#5d7a12', '#6b6f76'],
    escuro: ['#5aa9ec', '#f08a4b', '#5cc27a', '#c58ae6', '#f07aa0', '#3fc1cf', '#e0aa3e', '#9a92f2', '#a8cc4e', '#a9adb4'],
  ),
  'cool': (
    claro: ['#1b5fa8', '#0e7f86', '#2d7d4f', '#5a46c2', '#2f6c8f', '#4b7a1f', '#7140a8', '#16697a'],
    escuro: ['#62a8ee', '#3fc4c9', '#61c28b', '#9d8ff0', '#6fb4dc', '#9ccf5c', '#bb8ae8', '#4fbcd0'],
  ),
  'warm': (
    claro: ['#c2410c', '#b4231f', '#a15c00', '#be185d', '#8f4a1c', '#b45309', '#9f1d4f', '#7c5a14'],
    escuro: ['#f2884e', '#f2716b', '#e6a93a', '#f27aa9', '#d99a6c', '#f0b44a', '#e9799f', '#d4b66a'],
  ),
  'display': (
    claro: ['#1d6fb8', '#d1550f', '#2f8a4a', '#8e3fb0', '#c2285f', '#0f7c8a', '#9a6200', '#5446c9'],
    escuro: ['#3ba7ff', '#ffb547', '#4cd98f', '#ff6b8b', '#b48cff', '#34d3e0', '#f5e14a', '#ff8f4d'],
  ),
  'mono': (
    claro: ['#0b3a6b', '#3a7cc0', '#14518f', '#5a6f87', '#1e66b0', '#2b4a6b'],
    escuro: ['#cfe2f7', '#4f8fd8', '#a3c8ef', '#6c8fb5', '#76abe6', '#9db0c6'],
  ),
};

final _hex = RegExp(r'^#([0-9a-fA-F]{6})$');

/// Cor de "#rrggbb"; nula se não for.
Color? corDeHex(String? s) {
  final m = s == null ? null : _hex.firstMatch(s);
  return m == null ? null : Color(0xFF000000 | int.parse(m[1]!, radix: 16));
}

/// Cores da paleta no esquema. Identificador desconhecido usa a `default`, sem erro.
List<Color> resolverPaleta(String? id, Brightness esquema) {
  final p = paletasEmbutidas[id ?? 'default'] ?? paletasEmbutidas['default']!;
  return [for (final c in esquema == Brightness.dark ? p.escuro : p.claro) corDeHex(c)!];
}

/// Esquema do painel (`light`, `dark`) ou, sem ele, o do app.
Brightness resolverEsquema(DashboardTheme? tema, Brightness doApp) => switch (tema?.scheme) {
      'light' => Brightness.light,
      'dark' => Brightness.dark,
      _ => doApp,
    };

/// O tema resolvido de um painel.
class TemaDoPainel {
  const TemaDoPainel({
    required this.esquema,
    required this.paleta,
    required this.texto,
    required this.secundario,
    required this.borda,
    required this.fundo,
    required this.superficie,
    required this.primaria,
    required this.positivo,
    required this.negativo,
    required this.material,
  });

  final Brightness esquema;
  final List<Color> paleta;
  final Color texto, secundario, borda, fundo, superficie, primaria, positivo, negativo;

  /// O `ThemeData` do app no esquema do painel, para os componentes Material dentro do painel.
  final ThemeData material;

  /// Cor da série [i], dando a volta na paleta.
  Color serie(int i) => paleta[i % paleta.length];

  /// Resolve o tema do [painel] com o `ThemeData` do app. Com o esquema do painel diferente do app, usa o tema
  /// [escuroDoApp] ou [claroDoApp] informado, ou um derivado da cor primária do app.
  factory TemaDoPainel.resolver(DashboardTheme? painel, ThemeData doApp, {ThemeData? claroDoApp, ThemeData? escuroDoApp}) {
    final esquema = resolverEsquema(painel, doApp.brightness);
    final base = esquema == doApp.brightness
        ? doApp
        : (esquema == Brightness.dark ? escuroDoApp : claroDoApp) ??
            ThemeData(colorScheme: ColorScheme.fromSeed(seedColor: doApp.colorScheme.primary, brightness: esquema));
    final c = base.colorScheme;
    final escuro = esquema == Brightness.dark;
    final fundo = painel?.background is String ? corDeHex(painel!.background as String) : null;
    return TemaDoPainel(
      esquema: esquema,
      paleta: resolverPaleta(painel?.palette, esquema),
      texto: c.onSurface,
      secundario: c.onSurfaceVariant,
      borda: c.outlineVariant,
      fundo: fundo ?? c.surface,
      superficie: c.surfaceContainerLow,
      primaria: c.primary,
      // As mesmas do web (teal e red do Mantine), com contraste AA nos dois esquemas.
      positivo: escuro ? const Color(0xFF38D9A9) : const Color(0xFF087F5B),
      negativo: escuro ? const Color(0xFFFF6B6B) : const Color(0xFFC92A2A),
      material: base,
    );
  }
}

/// O tema do painel para os widgets abaixo dele.
class TemaDoPainelEscopo extends InheritedWidget {
  const TemaDoPainelEscopo({super.key, required this.tema, required super.child});
  final TemaDoPainel tema;

  static TemaDoPainel of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<TemaDoPainelEscopo>()!.tema;

  @override
  bool updateShouldNotify(TemaDoPainelEscopo oldWidget) => oldWidget.tema != tema;
}
