/*
 * Which words of a result to mark. Mirrors the backend (SearchText and SearchExcerpt), so what is
 * marked is what was searched for: whole words in any case, phrases with any punctuation between
 * their words, and never a word excluded with `-`.
 */

const TERM = /(-?)"([^"]*)"?|([^\s"]+)/g;
const NOT_WORD = /[^\p{L}\p{M}\p{N}]+/u;

/** Words and phrases a match may hold, each as its list of words. */
export function wantedTerms(typed: string): string[][] {
  const terms: string[][] = [];
  for (const [, minus, phrase, word] of typed.matchAll(TERM)) {
    if (minus === '-' || word?.startsWith('-') || word?.toLowerCase() === 'or') continue;
    const words = (phrase ?? word ?? '').split(NOT_WORD).filter((part) => part !== '');
    if (words.length > 0) terms.push(words);
  }
  return terms;
}

export type TextPart = { text: string; match: boolean };

/** Cuts `text` into parts, in order; joined together they are `text` again. */
export function splitMatches(text: string, terms: readonly string[][]): TextPart[] {
  if (terms.length === 0) return [{ text, match: false }];
  // The words hold only letters, marks and digits: nothing to escape. Longer terms first, so a
  // phrase is marked whole when one of its words was searched for too.
  const any = terms
    .map((words) => words.join('[^\\p{L}\\p{M}\\p{N}]+'))
    .sort((a, b) => b.length - a.length)
    .join('|');
  const pattern = new RegExp(`(?<![\\p{L}\\p{M}\\p{N}])(?:${any})(?![\\p{L}\\p{M}\\p{N}])`, 'giu');

  const parts: TextPart[] = [];
  let end = 0;
  for (const found of text.matchAll(pattern)) {
    if (found.index > end) parts.push({ text: text.slice(end, found.index), match: false });
    parts.push({ text: found[0], match: true });
    end = found.index + found[0].length;
  }
  if (end < text.length) parts.push({ text: text.slice(end), match: false });
  return parts;
}
