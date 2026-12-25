import { describe, expect, it } from 'vitest';
import { articleFixture } from '@/test/msw/knowledgeHandlers';
import {
  articleFormSchema,
  articleToFormValues,
  DEFAULT_FILTERS,
  EMPTY_FORM,
  filtersToApiParams,
  filtersToParams,
  parseFilters,
  TEXT_MAX,
  toArticleRequest,
} from '../schemas';

const CATEGORY = '00000000-0000-4000-8000-0000000000c1';
const parse = (query: string) => parseFilters(new URLSearchParams(query));

describe('article filters', () => {
  it('round-trips through the URL', () => {
    const query = `q=vpn+drop&status=ARCHIVED&categoryId=${CATEGORY}&sort=title&page=3`;
    expect(filtersToParams(parse(query)).toString()).toBe(query);
    expect(filtersToParams(DEFAULT_FILTERS).toString()).toBe('');
  });

  it('drops values that do not parse', () => {
    expect(parse('status=SECRET&categoryId=1&tagId=x&sort=password&page=-2')).toEqual(
      DEFAULT_FILTERS,
    );
    expect(parse(`q=${'a'.repeat(300)}`).q).toHaveLength(200);
  });

  it('leaves the order to the server unless one is chosen', () => {
    expect(filtersToApiParams(parse('q=vpn')).toString()).toBe('q=vpn&page=0&size=20');
    expect(filtersToApiParams(parse('q=vpn&sort=updatedAt')).get('sort')).toBe('updatedAt,desc');
    expect(filtersToApiParams(parse('sort=title&page=2')).toString()).toBe(
      'sort=title%2Casc&page=1&size=20',
    );
    // Without a search this is the default order already.
    expect(parse('sort=updatedAt').sort).toBe('');
  });
});

describe('article form', () => {
  it('requires a title and limits the text', () => {
    expect(articleFormSchema.safeParse({ ...EMPTY_FORM, title: '  ' }).success).toBe(false);
    expect(articleFormSchema.safeParse({ ...EMPTY_FORM, title: 'a' }).success).toBe(true);
    const long = articleFormSchema.safeParse({
      ...EMPTY_FORM,
      title: 'a',
      solution: 'x'.repeat(TEXT_MAX + 1),
    });
    expect(long.error?.issues[0]?.message).toBe('The solution must be at most 20,000 characters.');
  });

  it('sends every field back, blank ones as null', () => {
    const article = articleFixture();
    const request = toArticleRequest(articleToFormValues(article), article.relatedTickets);
    expect(request).toEqual({
      title: article.title,
      summary: article.summary,
      problem: article.problem,
      symptoms: null,
      rootCause: article.rootCause,
      technicalEnvironment: null,
      troubleshootingSteps: article.troubleshootingSteps,
      solution: article.solution,
      workaround: null,
      categoryId: article.categoryId,
      tagIds: article.tagIds,
      relatedTicketIds: [article.sourceTicketId],
    });
  });
});
