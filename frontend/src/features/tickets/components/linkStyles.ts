/*
 * Router links styled as the Button pills (ADR-018), for navigation actions that must stay links
 * (open in a new tab, right-click). Primary (terracotta) is for the single primary action of a view.
 */

const pill =
  'inline-flex h-9 items-center justify-center gap-2 rounded-full px-4 text-sm font-medium transition-colors duration-150 ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 focus-visible:ring-offset-background';

export const primaryLinkClass = `${pill} bg-primary text-primary-foreground hover:bg-primary/90`;

export const secondaryLinkClass = `${pill} bg-secondary text-secondary-foreground hover:bg-secondary/90`;

export const textLinkClass =
  'rounded-sm font-medium text-foreground underline-offset-4 hover:underline ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring';
