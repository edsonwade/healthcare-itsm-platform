import { type ReactNode } from 'react';
import { cn } from '@/lib/utils';

type Token =
  | { type: 'heading'; level: 1 | 2 | 3; children: InlineToken[] }
  | { type: 'paragraph'; children: InlineToken[] }
  | { type: 'code-block'; lang: string; text: string }
  | { type: 'ul'; items: InlineToken[][] }
  | { type: 'ol'; items: InlineToken[][] };

type InlineToken =
  | { type: 'text'; text: string }
  | { type: 'bold'; text: string }
  | { type: 'italic'; text: string }
  | { type: 'code'; text: string }
  | { type: 'link'; text: string; href: string };

function parseInline(text: string): InlineToken[] {
  const tokens: InlineToken[] = [];
  const pattern = /\*\*(.+?)\*\*|\*(.+?)\*|`([^`]+)`|\[([^\]]+)\]\((https?:\/\/[^)]+)\)/g;
  let last = 0;
  let match: RegExpExecArray | null;
  while ((match = pattern.exec(text)) !== null) {
    if (match.index > last) tokens.push({ type: 'text', text: text.slice(last, match.index) });
    if (match[1] !== undefined) tokens.push({ type: 'bold', text: match[1] });
    else if (match[2] !== undefined) tokens.push({ type: 'italic', text: match[2] });
    else if (match[3] !== undefined) tokens.push({ type: 'code', text: match[3] });
    else if (match[4] !== undefined && match[5] !== undefined)
      tokens.push({ type: 'link', text: match[4], href: match[5] });
    last = match.index + match[0].length;
  }
  if (last < text.length) tokens.push({ type: 'text', text: text.slice(last) });
  return tokens;
}

function at(lines: string[], i: number): string {
  return lines[i] ?? '';
}

function parseBlocks(source: string): Token[] {
  const lines = source.split('\n');
  const blocks: Token[] = [];
  let i = 0;

  while (i < lines.length) {
    const line = at(lines, i);

    if (line.startsWith('```')) {
      const lang = line.slice(3).trim();
      const codeLines: string[] = [];
      i++;
      while (i < lines.length && !at(lines, i).startsWith('```')) {
        codeLines.push(at(lines, i));
        i++;
      }
      blocks.push({ type: 'code-block', lang, text: codeLines.join('\n') });
      i++;
      continue;
    }

    const headingMatch = /^(#{1,3})\s+(.+)$/.exec(line);
    if (headingMatch !== null && headingMatch[1] !== undefined && headingMatch[2] !== undefined) {
      blocks.push({
        type: 'heading',
        level: headingMatch[1].length as 1 | 2 | 3,
        children: parseInline(headingMatch[2]),
      });
      i++;
      continue;
    }

    if (/^[-*]\s/.test(line)) {
      const items: InlineToken[][] = [];
      while (i < lines.length && /^[-*]\s/.test(at(lines, i))) {
        items.push(parseInline(at(lines, i).replace(/^[-*]\s/, '')));
        i++;
      }
      blocks.push({ type: 'ul', items });
      continue;
    }

    if (/^\d+\.\s/.test(line)) {
      const items: InlineToken[][] = [];
      while (i < lines.length && /^\d+\.\s/.test(at(lines, i))) {
        items.push(parseInline(at(lines, i).replace(/^\d+\.\s/, '')));
        i++;
      }
      blocks.push({ type: 'ol', items });
      continue;
    }

    if (line.trim() === '') {
      i++;
      continue;
    }

    const paraLines: string[] = [];
    while (i < lines.length) {
      const cur = at(lines, i);
      if (
        cur.trim() === '' ||
        cur.startsWith('#') ||
        cur.startsWith('```') ||
        /^[-*]\s/.test(cur) ||
        /^\d+\.\s/.test(cur)
      )
        break;
      paraLines.push(cur);
      i++;
    }
    blocks.push({ type: 'paragraph', children: parseInline(paraLines.join(' ')) });
  }

  return blocks;
}

function renderInline(tokens: InlineToken[], keyPrefix: string): ReactNode[] {
  return tokens.map((token, index) => {
    const key = `${keyPrefix}-${index}`;
    switch (token.type) {
      case 'text':
        return <span key={key}>{token.text}</span>;
      case 'bold':
        return <strong key={key}>{token.text}</strong>;
      case 'italic':
        return <em key={key}>{token.text}</em>;
      case 'code':
        return (
          <code key={key} className="rounded bg-muted px-1 py-0.5 font-mono text-xs">
            {token.text}
          </code>
        );
      case 'link':
        return (
          <a
            key={key}
            href={token.href}
            target="_blank"
            rel="noopener noreferrer"
            className="text-primary underline"
          >
            {token.text}
          </a>
        );
    }
  });
}

function renderBlock(block: Token, index: number): ReactNode {
  const key = `block-${index}`;
  switch (block.type) {
    case 'heading': {
      const content = renderInline(block.children, key);
      if (block.level === 1)
        return (
          <h1 key={key} className="text-lg font-semibold">
            {content}
          </h1>
        );
      if (block.level === 2)
        return (
          <h2 key={key} className="text-base font-semibold">
            {content}
          </h2>
        );
      return (
        <h3 key={key} className="text-sm font-semibold">
          {content}
        </h3>
      );
    }
    case 'paragraph':
      return (
        <p key={key} className="text-sm">
          {renderInline(block.children, key)}
        </p>
      );
    case 'code-block':
      return (
        <pre
          key={key}
          className="max-h-80 overflow-auto whitespace-pre-wrap rounded-xl border bg-muted/50 p-3 font-mono text-xs"
        >
          {block.text}
        </pre>
      );
    case 'ul':
      return (
        <ul key={key} className="list-disc pl-5 text-sm">
          {block.items.map((item, j) => (
            <li key={`${key}-${j}`}>{renderInline(item, `${key}-${j}`)}</li>
          ))}
        </ul>
      );
    case 'ol':
      return (
        <ol key={key} className="list-decimal pl-5 text-sm">
          {block.items.map((item, j) => (
            <li key={`${key}-${j}`}>{renderInline(item, `${key}-${j}`)}</li>
          ))}
        </ol>
      );
  }
}

type MarkdownPreviewProps = {
  source: string;
  className?: string;
};

export function MarkdownPreview({ source, className }: MarkdownPreviewProps) {
  if (source.trim() === '') {
    return <p className="text-sm text-muted-foreground">Nothing to preview.</p>;
  }
  const blocks = parseBlocks(source);
  return (
    <div className={cn('flex flex-col gap-2', className)}>
      {blocks.map((block, index) => renderBlock(block, index))}
    </div>
  );
}
