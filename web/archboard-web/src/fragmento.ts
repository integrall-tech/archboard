// Token e publicação da página de incorporação, no fragmento (#t=<token>&r=<publicação>): o fragmento não vai ao
// servidor nem aos logs (ADR-027, item 5).
export function lerFragmento(hash: string): { token: string; releaseId: string } | null {
  const q = new URLSearchParams(hash.replace(/^#/, ''));
  const token = q.get('t');
  const releaseId = q.get('r');
  return token && releaseId ? { token, releaseId } : null;
}
