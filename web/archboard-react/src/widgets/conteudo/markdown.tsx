// Markdown restrito do rich-text (RFC-003, seção 4.1; spec widgets, "Texto rico sem código de autor").
// Desenha títulos, parágrafos, listas, negrito, itálico e links https como elementos React. Nada vira
// HTML: o React escapa todo texto, e link com outro esquema fica como texto.
import type { ReactNode } from 'react';

export type Block =
  | { kind: 'heading'; level: 1 | 2 | 3; text: string }
  | { kind: 'paragraph'; text: string }
  | { kind: 'list'; ordered: boolean; items: string[] };

export function parseBlocks(source: string): Block[] {
  const blocks: Block[] = [];
  let para: string[] = [];
  let list: { ordered: boolean; items: string[] } | null = null;
  const flush = () => {
    if (para.length) blocks.push({ kind: 'paragraph', text: para.join(' ') });
    if (list) blocks.push({ kind: 'list', ...list });
    para = [];
    list = null;
  };
  for (const raw of source.replace(/\r\n?/g, '\n').split('\n')) {
    const line = raw.trim();
    const h = /^(#{1,3})\s+(.*)$/.exec(line);
    const ul = /^[-*]\s+(.*)$/.exec(line);
    const ol = /^\d+[.)]\s+(.*)$/.exec(line);
    if (line === '') { flush(); continue; }
    if (h) { flush(); blocks.push({ kind: 'heading', level: h[1]!.length as 1 | 2 | 3, text: h[2]! }); continue; }
    if (ul || ol) {
      const ordered = !!ol;
      if (para.length || (list && list.ordered !== ordered)) flush();
      list ??= { ordered, items: [] };
      list.items.push((ul ?? ol)![1]!);
      continue;
    }
    if (list) flush();
    para.push(line);
  }
  flush();
  return blocks;
}

/** Só https vira link. */
export function safeHref(href: string): string | null {
  try {
    const u = new URL(href);
    return u.protocol === 'https:' ? u.href : null;
  } catch {
    return null;
  }
}

const INLINE = /\*\*(.+?)\*\*|\*(.+?)\*|_(.+?)_|\[([^\]]+)\]\(([^)\s]+)\)/g;

export function renderInline(text: string, key = 'i'): ReactNode[] {
  const out: ReactNode[] = [];
  let last = 0;
  let n = 0;
  for (const m of text.matchAll(INLINE)) {
    const at = m.index ?? 0;
    if (at > last) out.push(text.slice(last, at));
    const k = `${key}.${n++}`;
    if (m[1] !== undefined) out.push(<strong key={k}>{renderInline(m[1], k)}</strong>);
    else if (m[2] !== undefined || m[3] !== undefined) out.push(<em key={k}>{renderInline((m[2] ?? m[3])!, k)}</em>);
    else {
      const href = safeHref(m[5]!);
      out.push(href
        ? <a key={k} href={href} target="_blank" rel="noopener noreferrer">{renderInline(m[4]!, k)}</a>
        : m[0]);
    }
    last = at + m[0].length;
  }
  if (last < text.length) out.push(text.slice(last));
  return out;
}

export function Markdown({ source, headingColor }: { source: string; headingColor?: string }) {
  return (
    <>
      {parseBlocks(source).map((b, i) => {
        if (b.kind === 'heading') {
          const Tag = (['h3', 'h4', 'h5'] as const)[b.level - 1]!;
          return <Tag key={i} style={{ margin: '0 0 0.4em', color: headingColor }}>{renderInline(b.text, `h${i}`)}</Tag>;
        }
        if (b.kind === 'list') {
          const Tag = b.ordered ? 'ol' : 'ul';
          return <Tag key={i} style={{ margin: '0 0 0.6em', paddingInlineStart: '1.4em' }}>{b.items.map((it, j) => <li key={j}>{renderInline(it, `l${i}.${j}`)}</li>)}</Tag>;
        }
        return <p key={i} style={{ margin: '0 0 0.6em' }}>{renderInline(b.text, `p${i}`)}</p>;
      })}
    </>
  );
}
