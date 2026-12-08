// Exemplo do archboard_flutter (tarefa 1.1 do add-flutter-renderer).
//
// Sem configuração, abre um painel de demonstração respondido dentro do app. Para ver um painel de um servidor do
// ArchBoard (modo serviço ou embarcado), passe o endereço da API, o token e o slot (ou a publicação):
//
//   flutter run --dart-define=ARCHBOARD_URL=https://servidor/api/v1/archboard \
//               --dart-define=ARCHBOARD_TOKEN=<token> --dart-define=ARCHBOARD_SLOT=<slot>
//
// O token entra só na execução: não fica no código nem no repositório. Num app de verdade, ele vem do login do app.
import 'dart:io';

import 'package:archboard_flutter/archboard_flutter.dart';
import 'package:flutter/material.dart';

import 'demonstracao.dart';

const _url = String.fromEnvironment('ARCHBOARD_URL');
const _token = String.fromEnvironment('ARCHBOARD_TOKEN');
const _slot = String.fromEnvironment('ARCHBOARD_SLOT');
const _publicacao = String.fromEnvironment('ARCHBOARD_RELEASE');

void main() => runApp(const ExemploApp());

class ExemploApp extends StatefulWidget {
  const ExemploApp({super.key});

  @override
  State<ExemploApp> createState() => _ExemploAppState();
}

class _ExemploAppState extends State<ExemploApp> {
  var _escuro = false;
  var _idioma = 'pt-BR';

  /// O painel de demonstração aberto: o comercial, o telão ou o mapa.
  var _demo = 'demo';

  late final ArchBoardApi _api = _url.isEmpty
      ? ArchBoardApi(
          baseUrl: 'https://demonstracao.local/api/v1/archboard',
          token: ({bool renovar = false}) async => 'demonstracao',
          httpClient: clienteDeDemonstracao(),
        )
      : ArchBoardApi(baseUrl: _url, token: ({bool renovar = false}) async => _token);

  // Uma guarda por usuário: aqui, a pasta temporária do aparelho. Num app de verdade, a pasta de cache do
  // `path_provider` (fora do backup), com o tenant e o usuário no caminho, apagada no logout (ver o README).
  late final GuardaLocal _guarda =
      GuardaEmArquivos(Directory('${Directory.systemTemp.path}/archboard/${_url.isEmpty ? 'demonstracao' : 'usuario'}'));

  @override
  Widget build(BuildContext context) => MaterialApp(
        title: 'ArchBoard',
        debugShowCheckedModeBanner: false,
        theme: ThemeData(colorSchemeSeed: const Color(0xFF1C7ED6)),
        darkTheme: ThemeData(colorSchemeSeed: const Color(0xFF1C7ED6), brightness: Brightness.dark),
        themeMode: _escuro ? ThemeMode.dark : ThemeMode.light,
        home: Scaffold(
          appBar: AppBar(
            title: Text(_url.isEmpty ? 'ArchBoard — demonstração' : 'ArchBoard'),
            actions: [
              if (_url.isEmpty)
                PopupMenuButton<String>(
                  tooltip: 'Painel',
                  icon: const Icon(Icons.dashboard_outlined),
                  onSelected: (d) => setState(() => _demo = d),
                  itemBuilder: (_) => const [
                    PopupMenuItem(value: 'demo', child: Text('Comercial')),
                    PopupMenuItem(value: 'telao', child: Text('Telão')),
                    PopupMenuItem(value: 'mapa', child: Text('Mapa por UF')),
                  ],
                ),
              PopupMenuButton<String>(
                tooltip: 'Idioma',
                icon: const Icon(Icons.translate),
                onSelected: (i) => setState(() => _idioma = i),
                itemBuilder: (_) => [
                  for (final i in ['pt-BR', 'en-US', 'es']) PopupMenuItem(value: i, child: Text(i)),
                ],
              ),
              IconButton(
                tooltip: 'Tema',
                icon: Icon(_escuro ? Icons.light_mode : Icons.dark_mode),
                onPressed: () => setState(() => _escuro = !_escuro),
              ),
            ],
          ),
          body: SafeArea(
            child: ArchBoardViewer(
              key: ValueKey(_demo),
              api: _api,
              releaseId: _url.isEmpty ? _demo : (_publicacao.isEmpty ? null : _publicacao),
              slot: _url.isEmpty || _publicacao.isNotEmpty ? null : _slot,
              idioma: _idioma,
              guarda: _guarda,
            ),
          ),
        ),
      );
}
