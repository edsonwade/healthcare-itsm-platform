import { useMemo, type ReactNode } from 'react';
import { textLinkClass } from '@/features/tickets/components/linkStyles';
import { cn } from '@/lib/utils';
import { parseMarkdown, type Block, type Inline } from '../markdown';

export type MarkdownProps = {
  source: string;
  className?: string;
};

/**
 * Article text as React elements, never as HTML: React escapes every piece of text, so nothing in
 * the source can become markup (see ../markdown.ts for what is supported).
 */
export function Markdown({ source, className }: MarkdownProps) {
  const blocks = useMemo(() => parseMarkdown(source), [source]);
  return (
    <div className={cn('flex min-w-0 flex-col gap-3 text-sm text-foreground', className)}>
      {renderBlocks(blocks)}
    </div>
  );
}

function renderBlocks(blocks: readonly Block[]): ReactNode[] {
  let rank = 0;
  return blocks.map((block, index) => {
    if (block.type === 'heading') {
      // The text sits under an h2, and heading levels must not skip: "###" alone becomes an h3.
      rank = Math.min(block.level, rank + 1);
      const Heading = (['h3', 'h4', 'h5', 'h6'] as const)[Math.min(rank, 4) - 1] ?? 'h6';
      return (
        <Heading key={index} className="break-words font-semibold">
          {renderInline(block.children)}
        </Heading>
      );
    }
    return renderBlock(block, index);
  });
}

function renderBlock(block: Exclude<Block, { type: 'heading' }>, key: number): ReactNode {
  switch (block.type) {
    case 'paragraph':
      return (
        <p key={key} className="whitespace-pre-wrap break-words">
          {renderInline(block.children)}
        </p>
      );
    case 'code':
      return (
        <pre
          key={key}
          className="whitespace-pre-wrap break-words rounded-xl border bg-muted/50 p-3 font-mono text-xs"
        >
          <code>{block.text}</code>
        </pre>
      );
    case 'quote':
      return (
        <blockquote
          key={key}
          className="flex flex-col gap-3 border-l-2 border-input pl-3 text-muted-foreground"
        >
          {renderBlocks(block.children)}
        </blockquote>
      );
    case 'list': {
      const items = block.items.map((item, index) => (
        <li key={index}>
          <div className="flex min-w-0 flex-col gap-1.5">{renderBlocks(item)}</div>
        </li>
      ));
      return block.ordered ? (
        <ol key={key} start={block.start} className="flex list-decimal flex-col gap-1 pl-6">
          {items}
        </ol>
      ) : (
        <ul key={key} className="flex list-disc flex-col gap-1 pl-6">
          {items}
        </ul>
      );
    }
    case 'rule':
      return <hr key={key} />;
  }
}

function renderInline(nodes: readonly Inline[]): ReactNode[] {
  return nodes.map((node, index) => {
    switch (node.type) {
      case 'text':
        return node.text;
      case 'code':
        return (
          <code key={index} className="rounded-sm bg-muted px-1 py-0.5 font-mono text-xs">
            {node.text}
          </code>
        );
      case 'strong':
        return <strong key={index}>{renderInline(node.children)}</strong>;
      case 'em':
        return <em key={index}>{renderInline(node.children)}</em>;
      case 'link':
        return (
          <a
            key={index}
            href={node.href}
            title={node.href}
            target="_blank"
            rel="noopener noreferrer"
            className={cn(textLinkClass, 'break-all underline')}
          >
            {node.text}
          </a>
        );
    }
  });
}
