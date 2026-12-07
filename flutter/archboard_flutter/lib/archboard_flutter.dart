/// Visualizador nativo de painéis do ArchBoard (ADR-014): o mesmo JSON do painel e a mesma API do visualizador web.
library;

export 'src/api/cliente.dart' show ArchBoardApi, TokenProvider;
export 'src/api/problema.dart' show ArchBoardProblem, ClientError;
export 'src/api/sse.dart' show EventoDoCanal;
export 'src/api/tipos.dart' show CanalDeTempoReal, DataField, DataRequest, DataResponse, Release;
export 'src/blueprint/motor.dart' show PedidoDeNavegacao, NavegarParaRota, NavegarParaPainel;
export 'src/i18n/traducao.dart' show Traducao, cadeiaDeIdiomas, idiomaPadrao;
export 'src/modelo/painel.g.dart';
export 'src/visualizador/guarda.dart' show GuardaLocal, GuardaEmArquivos, GuardaEmMemoria;
export 'src/visualizador/tema.dart' show TemaDoPainel, TemaDoPainelEscopo;
export 'src/visualizador/visualizador.dart' show ArchBoardViewer, SemVersaoNativa, versaoDeEsquemaSuportada, widgetsNativos;
export 'src/widgets/contrato.dart' show ContextoDoWidget, DefinicaoDeWidget, Papel, PapeisResolvidos, RegistroDeWidgets;
export 'src/widgets/formato.dart' show formatarNumero, agregar, paraNumero;
