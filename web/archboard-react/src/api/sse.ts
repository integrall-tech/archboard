// Leitura de SSE por fetch (ADR-011, adendo, item 4). O EventSource do navegador não envia o cabeçalho
// Authorization, de que precisam o token do hospedeiro e o link de exibição; por isso o canal é lido do corpo da
// resposta, em fluxo. A retomada envia Last-Event-ID como cabeçalho.
import { ArchBoardProblem, CLIENT_ERROR } from './problema';

/** Um evento do canal: `data` (com id) ou `status`. */
export interface StreamEvent {
  id?: string;
  event: string;
  data: unknown;
}

/** Lê um canal SSE e chama `onEvent` a cada evento; termina quando o servidor fecha ou o sinal aborta. */
export async function lerSse(resposta: Response, onEvent: (e: StreamEvent) => void, signal?: AbortSignal): Promise<void> {
  if (!resposta.ok || !resposta.body) {
    const texto = await resposta.text().catch(() => '');
    let corpo: unknown;
    try { corpo = JSON.parse(texto); } catch { corpo = undefined; }
    throw corpo && typeof corpo === 'object' && 'code' in (corpo as object)
      ? ArchBoardProblem.fromBody(resposta.status, corpo)
      : new ArchBoardProblem({ status: resposta.status, code: CLIENT_ERROR.HTTP, extensions: { status: resposta.status } });
  }
  const leitor = resposta.body.getReader();
  const decodificador = new TextDecoder();
  let resto = '';
  try {
    for (;;) {
      if (signal?.aborted) return;
      const { value, done } = await leitor.read();
      if (done) return;
      resto += decodificador.decode(value, { stream: true });
      // Eventos separados por linha em branco (\n\n ou \r\n\r\n).
      let fim: number;
      while ((fim = proximoFim(resto)) >= 0) {
        const bloco = resto.slice(0, fim);
        resto = resto.slice(fim).replace(/^(\r?\n){2}/, '');
        const ev = evento(bloco);
        if (ev) onEvent(ev);
      }
    }
  } finally {
    leitor.releaseLock();
  }
}

function proximoFim(texto: string): number {
  const a = texto.indexOf('\n\n');
  const b = texto.indexOf('\r\n\r\n');
  if (a < 0) return b;
  if (b < 0) return a;
  return Math.min(a, b);
}

/** Um bloco SSE em evento; comentário (batimento) e bloco sem dados não viram evento. */
export function evento(bloco: string): StreamEvent | null {
  let id: string | undefined;
  let nome = 'message';
  const dados: string[] = [];
  for (const linha of bloco.split(/\r?\n/)) {
    if (linha === '' || linha.startsWith(':')) continue;
    const i = linha.indexOf(':');
    const campo = i < 0 ? linha : linha.slice(0, i);
    const valor = i < 0 ? '' : linha.slice(i + 1).replace(/^ /, '');
    if (campo === 'id') id = valor;
    else if (campo === 'event') nome = valor;
    else if (campo === 'data') dados.push(valor);
  }
  if (dados.length === 0) return null;
  const texto = dados.join('\n');
  let data: unknown = texto;
  try { data = JSON.parse(texto); } catch { /* texto puro */ }
  return { id, event: nome, data };
}
