import { render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { axeViolations } from '@/test/a11y';
import { Markdown } from '../components/Markdown';
import { parseMarkdown, safeHref } from '../markdown';

const show = (source: string) => render(<Markdown source={source} />).container;

describe('Markdown sanitization', () => {
  it.each([
    '<script>alert(1)</script>',
    '<img src=x onerror=alert(1)>',
    '<a href="javascript:alert(1)">x</a>',
    '<svg onload=alert(1)></svg>',
    '- <iframe src="https://evil.example"></iframe>',
    '> **<b onclick=alert(1)>x</b>**',
    '```\n</code></pre><script>alert(1)</script>\n```',
  ])('shows HTML as text: %s', (source) => {
    const container = show(source);
    expect(container.querySelector('script, img, svg, iframe, b, [onclick], [onerror]')).toBeNull();
    expect(container.querySelector('a[href^="javascript"]')).toBeNull();
    expect(container.textContent).toContain('<');
  });

  it.each([
    '[x](javascript:alert)',
    '[x](JaVaScRiPt:alert)',
    '[x](data:text/html;base64,PHNjcmlwdD4=)',
    '[x](vbscript:msgbox)',
    '[x](file:///etc/passwd)',
    '[x](//evil.example/a)',
    '[x](/api/v1/auth/logout)',
    '![x](javascript:alert)',
  ])('does not link an unsafe URL and leaves it as written: %s', (source) => {
    const container = show(source);
    expect(container.querySelector('a, img')).toBeNull();
    expect(container).toHaveTextContent(source);
  });

  it('opens safe links in a new tab without passing on the page', () => {
    show('See [the guide](https://docs.example/vpn) or https://docs.example/a_(b).');
    const guide = screen.getByRole('link', { name: 'the guide' });
    expect(guide).toHaveAttribute('href', 'https://docs.example/vpn');
    expect(guide).toHaveAttribute('target', '_blank');
    expect(guide).toHaveAttribute('rel', 'noopener noreferrer');
    expect(screen.getByRole('link', { name: 'https://docs.example/a_(b)' })).toBeInTheDocument();
  });

  it('never loads an image: it becomes a link', () => {
    const container = show('![diagram](https://img.example/a.png)');
    expect(container.querySelector('img')).toBeNull();
    expect(screen.getByRole('link', { name: 'diagram' })).toBeInTheDocument();
    expect(container).toHaveTextContent(/^diagram$/);
  });

  it('accepts only http, https and mailto', () => {
    expect(safeHref('https://a.example/')).toBe('https://a.example/');
    expect(safeHref('mailto:help@a.example')).toBe('mailto:help@a.example');
    expect(safeHref('blob:https://a.example/1')).toBeNull();
    expect(safeHref('not a url')).toBeNull();
  });
});

describe('Markdown rendering', () => {
  it('renders the supported blocks', () => {
    const container = show(
      [
        '# Checks',
        'Some **bold**, *italic*, _also_ and `code`.',
        '',
        '- one',
        '  - nested',
        '- two',
        '',
        '3. third',
        '',
        '   ```',
        '   ping gw',
        '   ```',
        '4. fourth',
        '',
        '> quoted',
        '',
        '---',
      ].join('\n'),
    );
    expect(screen.getByRole('heading', { level: 3, name: 'Checks' })).toBeInTheDocument();
    expect(container.querySelector('strong')).toHaveTextContent('bold');
    expect([...container.querySelectorAll('em')].map((em) => em.textContent)).toEqual([
      'italic',
      'also',
    ]);
    const [bullets, nested, numbers] = screen.getAllByRole('list');
    expect(bullets?.children).toHaveLength(2);
    expect(bullets).toContainElement(nested as HTMLElement);
    expect(numbers).toHaveAttribute('start', '3');
    expect(numbers?.children).toHaveLength(2);
    expect(
      within(numbers as HTMLElement)
        .getByText('ping gw')
        .closest('pre'),
    ).not.toBeNull();
    expect(container.querySelector('blockquote')).toHaveTextContent('quoted');
    expect(container.querySelector('hr')).toBeInTheDocument();
  });

  it('does not skip heading levels', async () => {
    const container = show('### First\n\n##### Second\n\n# Third');
    expect(screen.getAllByRole('heading').map((heading) => heading.tagName)).toEqual([
      'H3',
      'H4',
      'H3',
    ]);
    expect(await axeViolations(container)).toEqual([]);
  });

  it.each([
    'ERR_TUNNEL_CLOSED in MY_APP_NAME',
    'C:\\logs\\*.log and D:\\*.txt',
    'cp *.log,*.txt **/*.tmp',
    '\\\\server\\share\\_old_',
    '2 * 3 * 4 and a*b*c',
    'SELECT * FROM t WHERE a = "*"',
    'line one\n    indented line\nline three',
    '#hashtag and 10.0.0.1',
  ])('keeps plain ticket text exactly as written: %s', (source) => {
    expect(parseMarkdown(source)).toEqual([
      { type: 'paragraph', children: [{ type: 'text', text: source }] },
    ]);
  });

  it('reads Windows line endings and an unclosed code block', () => {
    expect(parseMarkdown('a\r\nb\r\n\r\n```\r\nc\r\n\r\n# d')).toEqual([
      { type: 'paragraph', children: [{ type: 'text', text: 'a\nb' }] },
      { type: 'code', text: 'c\n\n# d' },
    ]);
  });

  it.each([
    ['nested quotes', '>'.repeat(20_000)],
    ['nested lists', '- '.repeat(10_000) + 'x'],
    ['asterisks', 'x ' + '*'.repeat(19_998)],
    ['open emphasis', '*a '.repeat(6_600)],
    ['open strong', '**a '.repeat(5_000)],
    ['open links', '[a]('.repeat(5_000)],
    ['open brackets', '['.repeat(20_000)],
    ['backticks', 'x ' + '`'.repeat(19_998)],
    ['blank items', '- a\n\n'.repeat(4_000)],
  ])('survives hostile text of the maximum length: %s', (_, source) => {
    // Rendering it at all is the assertion: a deep recursion or a runaway search would fail here.
    expect(show(source).textContent).not.toBe('');
  });
});
