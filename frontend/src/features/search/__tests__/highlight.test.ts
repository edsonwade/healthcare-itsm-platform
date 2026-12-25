import { describe, expect, it } from 'vitest';
import { splitMatches, wantedTerms } from '../highlight';

/** The text with the marked parts in brackets. */
const mark = (text: string, typed: string) =>
  splitMatches(text, wantedTerms(typed))
    .map((part) => (part.match ? `[${part.text}]` : part.text))
    .join('');

describe('wantedTerms', () => {
  it('reads words and phrases, without operators and exclusions', () => {
    expect(wantedTerms('vpn "rekey timer" or gateway -wifi -"home office"')).toEqual([
      ['vpn'],
      ['rekey', 'timer'],
      ['gateway'],
    ]);
  });

  it('accepts unfinished quotes, punctuation and nothing at all', () => {
    expect(wantedTerms('"rekey timer')).toEqual([['rekey', 'timer']]);
    expect(wantedTerms('ERR_TUNNEL (.*)')).toEqual([['ERR', 'TUNNEL']]);
    expect(wantedTerms('')).toEqual([]);
    expect(wantedTerms('-wifi or "" --')).toEqual([]);
  });
});

describe('splitMatches', () => {
  it('marks whole words in any case', () => {
    expect(mark('VPN down: the vpn, not the VPNs', 'vpn')).toBe(
      '[VPN] down: the [vpn], not the VPNs',
    );
  });

  it('marks accented words whole', () => {
    expect(mark('Impressão falhou, impressãozinha', 'IMPRESSÃO')).toBe(
      '[Impressão] falhou, impressãozinha',
    );
  });

  it('marks a phrase whole, whatever is between its words', () => {
    expect(mark('Timer: rekey-timer is short', 'timer "rekey timer"')).toBe(
      '[Timer]: [rekey-timer] is short',
    );
  });

  it('leaves excluded words and texts without a match alone', () => {
    expect(mark('Wifi drops', 'drops -wifi')).toBe('Wifi [drops]');
    expect(splitMatches('Wifi drops', [])).toEqual([{ text: 'Wifi drops', match: false }]);
    expect(splitMatches('Wifi drops', [['vpn']])).toEqual([{ text: 'Wifi drops', match: false }]);
  });

  it('never loses a character', () => {
    const text = '  a.b*c (a) [a] $& a';
    const parts = splitMatches(text, wantedTerms('a $& .*'));
    expect(parts.map((part) => part.text).join('')).toBe(text);
  });
});
