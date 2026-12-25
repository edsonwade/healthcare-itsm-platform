/*
 * Markdown parser for article text (SECURITY_STANDARDS.md: sanitized markdown, no raw HTML).
 * It returns a small tree that components/Markdown.tsx turns into React elements, so no HTML
 * string ever exists: tags in the source stay visible text, and a link needs a safe scheme.
 *
 * Supported: headings, paragraphs, bullet and numbered lists (nested), quotes, fenced code, rules,
 * bold, italic, inline code, links and bare URLs. Everything else is shown as written. Article text
 * often comes from a ticket, so plain text must survive: line breaks are kept, and paths, file
 * patterns and names such as ERR_TUNNEL_CLOSED are not taken for markup. For the same reason there
 * are no backslash escapes. Images are shown as links: the app loads nothing from other hosts.
 */

export type Inline =
  | { type: 'text'; text: string }
  | { type: 'code'; text: string }
  | { type: 'link'; href: string; text: string }
  | { type: 'strong' | 'em'; children: Inline[] };

export type HeadingLevel = 1 | 2 | 3 | 4 | 5 | 6;

export type Block =
  | { type: 'heading'; level: HeadingLevel; children: Inline[] }
  | { type: 'paragraph'; children: Inline[] }
  | { type: 'code'; text: string }
  | { type: 'quote'; children: Block[] }
  | { type: 'list'; ordered: boolean; start: number; items: Block[][] }
  | { type: 'rule' };

const SAFE_SCHEMES: readonly string[] = ['http:', 'https:', 'mailto:'];

/** The absolute URL when its scheme is safe to link to, otherwise null. */
export function safeHref(url: string): string | null {
  try {
    const parsed = new URL(url);
    return SAFE_SCHEMES.includes(parsed.protocol) ? parsed.href : null;
  } catch {
    return null;
  }
}

/* ----- Inline ----- */

// Every repetition is bounded, so hostile text cannot make the search take quadratic time.
const INLINE = new RegExp(
  [
    '`(?<code>[^`\\n]{1,1000})`',
    '!?\\[(?<label>[^[\\]\\n]{1,300})\\]\\((?<url>[^\\s()]{1,2000})\\)',
    '(?<bare>https?://[^\\s<>"`]{1,2000})',
    '(?<![\\w\\\\*])\\*\\*(?=[^\\s.\\\\/])(?<strong>[^\\n]{1,500}?)(?<=[^\\s\\\\])\\*\\*(?![\\w*])',
    '(?<![\\w\\\\*])\\*(?=[^\\s*.\\\\/])(?<star>[^\\n*]{1,500})(?<=[^\\s\\\\])\\*(?![\\w*])',
    '(?<![\\w\\\\])_(?=[^\\s_])(?<underscore>[^\\n_]{1,500})(?<=[^\\s\\\\])_(?!\\w)',
  ].join('|'),
  'g',
);

/** Punctuation that ends the sentence, not the URL; a closing bracket stays if it was opened. */
function trimUrl(url: string): string {
  let end = url.length;
  while (end > 0) {
    const last = url.charAt(end - 1);
    const closes = last === ')' && !url.slice(0, end).includes('(');
    if (!closes && !'.,;:!?*_\'"]'.includes(last)) break;
    end -= 1;
  }
  return url.slice(0, end);
}

export function parseInline(source: string): Inline[] {
  const nodes: Inline[] = [];
  let done = 0;
  const pushText = (text: string) => {
    if (text !== '') nodes.push({ type: 'text', text });
  };
  for (const match of source.matchAll(INLINE)) {
    const { code, label, url, bare, strong, star, underscore } = match.groups ?? {};
    let length = match[0].length;
    let node: Inline;
    if (code !== undefined) {
      node = { type: 'code', text: code };
    } else if (strong !== undefined) {
      node = { type: 'strong', children: parseInline(strong) };
    } else if (star !== undefined || underscore !== undefined) {
      node = { type: 'em', children: parseInline(star ?? underscore ?? '') };
    } else {
      const target = bare !== undefined ? trimUrl(bare) : (url ?? '');
      const href = safeHref(target);
      // An unsafe or broken link stays as written, so the reader sees what it was.
      if (href === null) continue;
      if (bare !== undefined) length = target.length;
      node = { type: 'link', href, text: label ?? target };
    }
    pushText(source.slice(done, match.index));
    nodes.push(node);
    done = match.index + length;
  }
  pushText(source.slice(done));
  return nodes;
}

/* ----- Blocks ----- */

const FENCE = /^ {0,3}(`{3,}|~{3,})/;
const HEADING = /^ {0,3}(#{1,6})[ \t]+(\S.*)$/;
const RULE = /^ {0,3}(?:(?:\*[ \t]*){3,}|(?:-[ \t]*){3,}|(?:_[ \t]*){3,})$/;
const QUOTE = /^ {0,3}> ?/;
const ITEM = /^([ \t]*)([-*+]|\d{1,9}[.)])([ \t]+)(?=\S)/;
/** Deeper quotes and lists are shown as text: the parser and the renderer are recursive. */
const MAX_DEPTH = 8;

const isBlank = (line: string) => line.trim() === '';
const indentOf = (line: string) => line.length - line.trimStart().length;

type Item = { indent: number; ordered: boolean; number: number; contentAt: number };

function itemOf(line: string): Item | null {
  const match = ITEM.exec(line);
  if (match === null || RULE.test(line)) return null;
  const marker = match[2] ?? '';
  const ordered = /\d/.test(marker);
  return {
    indent: (match[1] ?? '').length,
    ordered,
    number: ordered ? Number.parseInt(marker, 10) : 1,
    contentAt: match[0].length,
  };
}

/** Whether `line` ends a paragraph. A numbered item does so only as "1.", as in CommonMark. */
function startsBlock(line: string): boolean {
  if (FENCE.test(line) || HEADING.test(line) || RULE.test(line) || QUOTE.test(line)) return true;
  const item = itemOf(line);
  return item !== null && (!item.ordered || item.number === 1);
}

export function parseMarkdown(source: string): Block[] {
  return parseBlocks(source.replace(/\r\n?/g, '\n').split('\n'), 0);
}

function parseBlocks(lines: string[], depth: number): Block[] {
  const blocks: Block[] = [];
  const lineAt = (index: number) => lines[index] ?? '';
  let i = 0;

  while (i < lines.length) {
    const line = lineAt(i);
    if (isBlank(line)) {
      i += 1;
      continue;
    }

    const fence = FENCE.exec(line)?.[1];
    if (fence !== undefined) {
      const body: string[] = [];
      i += 1;
      // An unclosed fence runs to the end of the text, as in CommonMark.
      while (i < lines.length && !closesFence(lineAt(i), fence)) {
        body.push(lineAt(i));
        i += 1;
      }
      i += 1;
      blocks.push({ type: 'code', text: body.join('\n') });
      continue;
    }

    const heading = HEADING.exec(line);
    if (heading !== null) {
      blocks.push({
        type: 'heading',
        level: (heading[1] ?? '#').length as HeadingLevel,
        children: parseInline((heading[2] ?? '').trimEnd()),
      });
      i += 1;
      continue;
    }

    if (RULE.test(line)) {
      blocks.push({ type: 'rule' });
      i += 1;
      continue;
    }

    if (depth < MAX_DEPTH && QUOTE.test(line)) {
      const body: string[] = [];
      while (i < lines.length && QUOTE.test(lineAt(i))) {
        body.push(lineAt(i).replace(QUOTE, ''));
        i += 1;
      }
      blocks.push({ type: 'quote', children: parseBlocks(body, depth + 1) });
      continue;
    }

    const first = depth < MAX_DEPTH ? itemOf(line) : null;
    if (first !== null) {
      const { items, next } = readList(lines, i, first);
      blocks.push({
        type: 'list',
        ordered: first.ordered,
        start: first.number,
        items: items.map((item) => parseBlocks(item, depth + 1)),
      });
      i = next;
      continue;
    }

    const body = [line];
    i += 1;
    while (i < lines.length && !isBlank(lineAt(i)) && !startsBlock(lineAt(i))) {
      body.push(lineAt(i));
      i += 1;
    }
    blocks.push({ type: 'paragraph', children: parseInline(body.join('\n').trimEnd()) });
  }
  return blocks;
}

function closesFence(line: string, fence: string): boolean {
  const text = line.trim();
  return text.length >= fence.length && text === fence.charAt(0).repeat(text.length);
}

/**
 * The lines of each item of the list that starts at `from`, without their markers and indentation.
 * An item goes on over indented lines, blank lines followed by one, and unindented text right below.
 */
function readList(lines: string[], from: number, first: Item) {
  const items: string[][] = [];
  let current: string[] = [];
  let contentAt = first.contentAt;
  let blanks = 0;
  let i = from;

  for (; i < lines.length; i += 1) {
    const line = lines[i] ?? '';
    if (isBlank(line)) {
      blanks += 1;
      continue;
    }
    const item = itemOf(line);
    if (item !== null && item.indent < first.indent + 2) {
      if (item.ordered !== first.ordered) break;
      current = [line.slice(item.contentAt)];
      items.push(current);
      contentAt = item.contentAt;
      blanks = 0;
      continue;
    }
    const indented = indentOf(line) >= first.indent + 2;
    if (!indented && (blanks > 0 || startsBlock(line))) break;
    current.push(
      ...Array<string>(blanks).fill(''),
      line.slice(Math.min(indentOf(line), contentAt)),
    );
    blanks = 0;
  }
  return { items, next: i - blanks };
}
