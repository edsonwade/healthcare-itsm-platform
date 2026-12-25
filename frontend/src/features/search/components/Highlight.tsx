import { splitMatches } from '../highlight';

export type HighlightProps = {
  text: string;
  /** See `wantedTerms`. */
  terms: readonly string[][];
};

/** `text` with the searched words marked; bold and underlined, so not by color alone. */
export function Highlight({ text, terms }: HighlightProps) {
  return (
    <>
      {splitMatches(text, terms).map((part, index) =>
        part.match ? (
          <mark
            key={index}
            className="rounded-sm bg-accent font-semibold text-accent-foreground underline decoration-ring underline-offset-2"
          >
            {part.text}
          </mark>
        ) : (
          part.text
        ),
      )}
    </>
  );
}
