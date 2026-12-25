import type { TicketStatus } from '@/components/common';

/*
 * Knowledge API shapes (backend KnowledgeArticleController and ArticleDtos under /api/v1).
 * Instants are ISO-8601 strings.
 */

export type ArticleStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';

export type RelatedTicket = {
  id: string;
  easyVistaReference: string;
  subject: string;
  status: TicketStatus;
};

/** The long text fields of an article, written in markdown. */
export type ArticleTextField =
  | 'problem'
  | 'symptoms'
  | 'rootCause'
  | 'technicalEnvironment'
  | 'troubleshootingSteps'
  | 'solution'
  | 'workaround';

/** `GET /knowledge-articles/{id}` (backend `ArticleResponse`). */
export type Article = Record<ArticleTextField, string | null> & {
  id: string;
  title: string;
  summary: string | null;
  categoryId: string | null;
  /** The ticket it was created from, also listed in `relatedTickets`. */
  sourceTicketId: string | null;
  status: ArticleStatus;
  publishedAt: string | null;
  tagIds: string[];
  relatedTickets: RelatedTicket[];
  createdAt: string;
  createdBy: string;
  updatedAt: string;
  updatedBy: string;
  version: number;
};

/** One row of `GET /knowledge-articles` (backend `ArticleSummaryResponse`). */
export type ArticleSummary = Pick<
  Article,
  | 'id'
  | 'title'
  | 'summary'
  | 'categoryId'
  | 'sourceTicketId'
  | 'status'
  | 'publishedAt'
  | 'tagIds'
  | 'createdAt'
  | 'updatedAt'
  | 'updatedBy'
  | 'version'
>;

/** Body of `POST /knowledge-articles`. */
export type ArticleRequest = Record<ArticleTextField, string | null> & {
  title: string;
  summary: string | null;
  categoryId: string | null;
  tagIds: string[];
  relatedTicketIds: string[];
};

/** Body of `PUT /knowledge-articles/{id}`: full replacement with the version last read. */
export type UpdateArticleRequest = ArticleRequest & { version: number };

/** `''` is the server's order: most relevant first for a search, last updated first otherwise. */
export type ArticleSort = '' | 'updatedAt' | 'createdAt' | 'publishedAt' | 'title';

/** List filters as kept in the URL search params. `page` is 1-based (the API is 0-based). */
export type ArticleFilters = {
  q: string;
  /** `null` is drafts and published articles: the server hides the archived ones. */
  status: ArticleStatus | null;
  categoryId: string | null;
  tagId: string | null;
  sort: ArticleSort;
  page: number;
};
