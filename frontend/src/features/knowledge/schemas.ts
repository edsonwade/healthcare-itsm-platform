import { z } from 'zod';
import type {
  Article,
  ArticleFilters,
  ArticleRequest,
  ArticleSort,
  ArticleStatus,
  ArticleTextField,
  RelatedTicket,
} from './types';

/*
 * List filters live in the URL search params; values that do not parse are dropped, so a
 * hand-edited URL never reaches the API malformed. The form schema mirrors the backend limits
 * (ArticleDtos); the server stays authoritative.
 */

export const PAGE_SIZE = 20;
export const SEARCH_MAX = 200;
export const TITLE_MAX = 255;
export const SUMMARY_MAX = 1_000;
export const TEXT_MAX = 20_000;
export const TAGS_MAX = 20;
export const TICKETS_MAX = 20;

/** The text sections of an article, in reading order (Doc §3.13). */
export const ARTICLE_SECTIONS: readonly { field: ArticleTextField; label: string }[] = [
  { field: 'problem', label: 'Problem' },
  { field: 'symptoms', label: 'Symptoms' },
  { field: 'rootCause', label: 'Root cause' },
  { field: 'technicalEnvironment', label: 'Technical environment' },
  { field: 'troubleshootingSteps', label: 'Troubleshooting steps' },
  { field: 'solution', label: 'Solution' },
  { field: 'workaround', label: 'Workaround' },
];

/* ----- List filters ----- */

export const DEFAULT_FILTERS: ArticleFilters = {
  q: '',
  status: null,
  categoryId: null,
  tagId: null,
  sort: '',
  page: 1,
};

const uuid = z.uuid();
const status = z.enum(['DRAFT', 'PUBLISHED', 'ARCHIVED']) satisfies z.ZodType<ArticleStatus>;
const sort = z.enum(['updatedAt', 'createdAt', 'publishedAt', 'title']);

const uuidOrNull = (value: string | null) =>
  value !== null && uuid.safeParse(value).success ? value : null;

function parseSort(value: string | null, q: string): ArticleSort {
  const parsed = sort.safeParse(value);
  // Without a search, "last updated" already is the server's own order.
  if (!parsed.success || (parsed.data === 'updatedAt' && q === '')) return '';
  return parsed.data;
}

export function parseFilters(params: URLSearchParams): ArticleFilters {
  const q = (params.get('q') ?? '').trim().slice(0, SEARCH_MAX);
  const parsedStatus = status.safeParse(params.get('status'));
  const page = params.get('page');
  return {
    q,
    status: parsedStatus.success ? parsedStatus.data : null,
    categoryId: uuidOrNull(params.get('categoryId')),
    tagId: uuidOrNull(params.get('tagId')),
    sort: parseSort(params.get('sort'), q),
    page: page !== null && /^\d{1,6}$/.test(page) ? Math.max(1, Number(page)) : 1,
  };
}

/** Search params for the page URL, in a fixed order; defaults are left out. */
export function filtersToParams(filters: ArticleFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.q !== '') params.set('q', filters.q);
  if (filters.status !== null) params.set('status', filters.status);
  if (filters.categoryId !== null) params.set('categoryId', filters.categoryId);
  if (filters.tagId !== null) params.set('tagId', filters.tagId);
  if (filters.sort !== '') params.set('sort', filters.sort);
  if (filters.page > 1) params.set('page', String(filters.page));
  return params;
}

/** Query string for `GET /knowledge-articles`: 0-based page, and a direction for the sort. */
export function filtersToApiParams(filters: ArticleFilters): URLSearchParams {
  const params = filtersToParams(filters);
  params.set('page', String(filters.page - 1));
  params.set('size', String(PAGE_SIZE));
  if (filters.sort !== '') {
    params.set('sort', `${filters.sort},${filters.sort === 'title' ? 'asc' : 'desc'}`);
  }
  return params;
}

export function hasActiveFilters(filters: ArticleFilters): boolean {
  return (
    filters.q !== '' ||
    filters.status !== null ||
    filters.categoryId !== null ||
    filters.tagId !== null
  );
}

/* ----- Article form ----- */

const optionalText = (max: number, label: string) =>
  z.string().max(max, `${label} must be at most ${max.toLocaleString('en')} characters.`);

export const articleFormSchema = z.object({
  title: z
    .string()
    .trim()
    .min(1, 'Enter a title.')
    .max(TITLE_MAX, `The title must be at most ${TITLE_MAX} characters.`),
  summary: optionalText(SUMMARY_MAX, 'The summary'),
  problem: optionalText(TEXT_MAX, 'The problem'),
  symptoms: optionalText(TEXT_MAX, 'The symptoms'),
  rootCause: optionalText(TEXT_MAX, 'The root cause'),
  technicalEnvironment: optionalText(TEXT_MAX, 'The technical environment'),
  troubleshootingSteps: optionalText(TEXT_MAX, 'The troubleshooting steps'),
  solution: optionalText(TEXT_MAX, 'The solution'),
  workaround: optionalText(TEXT_MAX, 'The workaround'),
  categoryId: z.string(),
  tagIds: z.array(z.string()).max(TAGS_MAX, `Choose at most ${TAGS_MAX} tags.`),
});

export type ArticleFormValues = z.infer<typeof articleFormSchema>;

/** Form fields the backend can name in a 400 `errors[]` entry. */
export const ARTICLE_FORM_FIELDS = articleFormSchema.keyof().options;

export const EMPTY_FORM: ArticleFormValues = {
  title: '',
  summary: '',
  problem: '',
  symptoms: '',
  rootCause: '',
  technicalEnvironment: '',
  troubleshootingSteps: '',
  solution: '',
  workaround: '',
  categoryId: '',
  tagIds: [],
};

export function articleToFormValues(article: Article): ArticleFormValues {
  return {
    title: article.title,
    summary: article.summary ?? '',
    problem: article.problem ?? '',
    symptoms: article.symptoms ?? '',
    rootCause: article.rootCause ?? '',
    technicalEnvironment: article.technicalEnvironment ?? '',
    troubleshootingSteps: article.troubleshootingSteps ?? '',
    solution: article.solution ?? '',
    workaround: article.workaround ?? '',
    categoryId: article.categoryId ?? '',
    tagIds: [...article.tagIds],
  };
}

const blankToNull = (value: string): string | null => (value.trim() === '' ? null : value);

export function toArticleRequest(
  values: ArticleFormValues,
  relatedTickets: readonly RelatedTicket[],
): ArticleRequest {
  return {
    title: values.title.trim(),
    summary: blankToNull(values.summary),
    problem: blankToNull(values.problem),
    symptoms: blankToNull(values.symptoms),
    rootCause: blankToNull(values.rootCause),
    technicalEnvironment: blankToNull(values.technicalEnvironment),
    troubleshootingSteps: blankToNull(values.troubleshootingSteps),
    solution: blankToNull(values.solution),
    workaround: blankToNull(values.workaround),
    categoryId: blankToNull(values.categoryId),
    tagIds: [...values.tagIds],
    relatedTicketIds: relatedTickets.map((ticket) => ticket.id),
  };
}
