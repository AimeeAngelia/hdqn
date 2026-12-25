import { qs, request } from './http'
import type { ImportResult } from '../types/common'
import type {
  Article,
  ArticleInput,
  ArticleQuery,
  ArticleSummary,
  EventInput,
  EventItem,
  EventQuery,
  LedgerMeta,
  LedgerStats,
  LinkedPlan,
  Plan,
  PlanInput,
  PlanQuery,
  PlanSummary,
} from '../types/ledger'

export const ledgerApi = {
  stats: (month: string) => request<LedgerStats>(`/ledger/stats?${qs({ month })}`),
  meta: () => request<LedgerMeta>('/ledger/meta'),

  listArticles: (query: ArticleQuery) =>
    request<{ items: Article[]; summary: ArticleSummary }>(`/ledger/articles?${qs(query as Record<string, unknown>)}`),
  createArticle: (input: ArticleInput) =>
    request<{ item: Article; linked_plan: LinkedPlan | null }>('/ledger/articles', { method: 'POST', body: input }),
  updateArticle: (id: number, input: ArticleInput) =>
    request<{ item: Article; linked_plan: LinkedPlan | null }>(`/ledger/articles/${id}`, { method: 'PUT', body: input }),
  deleteArticle: (id: number) => request<void>(`/ledger/articles/${id}`, { method: 'DELETE' }),
  bulkDeleteArticles: (ids: number[]) =>
    request<{ deleted: number }>('/ledger/articles/bulk-delete', { method: 'POST', body: { ids } }),
  importArticles: (rows: unknown[]) =>
    request<ImportResult>('/ledger/articles/import', { method: 'POST', body: { rows } }),

  listPlans: (query: PlanQuery) =>
    request<{ items: Plan[]; summary: PlanSummary; month: string | null }>(
      `/ledger/plans?${qs(query as Record<string, unknown>)}`,
    ),
  createPlan: (input: PlanInput) =>
    request<{ item: Plan }>('/ledger/plans', { method: 'POST', body: input }),
  updatePlan: (id: number, input: PlanInput) =>
    request<{ item: Plan }>(`/ledger/plans/${id}`, { method: 'PUT', body: input }),
  deletePlan: (id: number) => request<void>(`/ledger/plans/${id}`, { method: 'DELETE' }),
  bulkDeletePlans: (ids: number[]) =>
    request<{ deleted: number }>('/ledger/plans/bulk-delete', { method: 'POST', body: { ids } }),
  importPlans: (rows: unknown[]) =>
    request<ImportResult>('/ledger/plans/import', { method: 'POST', body: { rows } }),
  linkPlan: (id: number, articleId: number) =>
    request<{ item: Plan }>(`/ledger/plans/${id}/link`, { method: 'POST', body: { article_id: articleId } }),
  unlinkPlan: (id: number) => request<void>(`/ledger/plans/${id}/link`, { method: 'DELETE' }),

  listEvents: (query: EventQuery = {}) =>
    request<{ items: EventItem[] }>(`/ledger/events?${qs(query as Record<string, unknown>)}`),
  createEvent: (input: EventInput) =>
    request<{ item: EventItem }>('/ledger/events', { method: 'POST', body: input }),
  updateEvent: (id: number, input: EventInput) =>
    request<{ item: EventItem }>(`/ledger/events/${id}`, { method: 'PUT', body: input }),
  deleteEvent: (id: number) => request<void>(`/ledger/events/${id}`, { method: 'DELETE' }),
  importEvents: (rows: unknown[]) =>
    request<ImportResult>('/ledger/events/import', { method: 'POST', body: { rows } }),
}
