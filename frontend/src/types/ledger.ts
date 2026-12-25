import type { Owned } from './common'

export type ArticleStatus = 'draft' | 'laid_out' | 'published'
export type PlanState = 'pending' | 'done' | 'overdue'

export interface Article extends Owned {
  id: number
  title: string
  status: ArticleStatus
  url: string | null
  publisher: string | null
  typesetter: string | null
  copywriter: string | null
  photographer: string | null
  source: string | null
  publishDate: string | null
  planId: number | null
  planTitle?: string | null
  planDate?: string | null
  remark: string | null
  createdAt: string
  updatedAt: string
}

export interface ArticleInput {
  title: string
  status: ArticleStatus
  url?: string | null
  publisher?: string | null
  typesetter?: string | null
  copywriter?: string | null
  photographer?: string | null
  source?: string | null
  publishDate?: string | null
  remark?: string | null
  planId?: number | null
  force?: boolean
}

export interface Plan extends Owned {
  id: number
  plannedDate: string
  title: string
  plannedTypesetter: string | null
  category: string | null
  remark: string | null
  articleId: number | null
  createdAt: string
  updatedAt: string
  state: PlanState
  articleStatus: ArticleStatus | null
  articleUrl: string | null
  articlePublisher: string | null
  articleTypesetter: string | null
  articlePublishDate: string | null
}

export interface PlanInput {
  plannedDate: string
  title: string
  plannedTypesetter?: string | null
  category?: string | null
  remark?: string | null
}

export interface LinkedPlan {
  id: number
  title: string
  plannedDate: string
}

export interface EventItem extends Owned {
  id: number
  name: string
  eventDate: string
  location: string | null
  chief: string | null
  hostCamera: string | null
  sideCamera: string | null
  copywriter: string | null
  typesetter: string | null
  editor: string | null
  duty: string | null
  remark: string | null
  createdAt: string
  updatedAt: string
}

export interface EventInput {
  name: string
  eventDate: string
  location?: string | null
  chief?: string | null
  hostCamera?: string | null
  sideCamera?: string | null
  copywriter?: string | null
  typesetter?: string | null
  editor?: string | null
  duty?: string | null
  remark?: string | null
}

export interface ArticleSummary {
  published: number
  laidOut: number
  draft: number
}

export interface PlanSummary {
  total: number
  done: number
  pending: number
  overdue: number
}

export interface LedgerStats {
  month: string
  today: string
  publishedCount: number
  totalPublished: number
  waiting: {
    id: number
    title: string
    typesetter: string | null
    publisher: string | null
    ownerName: string | null
    updatedAt: string
  }[]
  waitingCount: number
  draftCount: number
  planTotal: number
  planDone: number
  planPending: number
  planOverdue: number
  byPerson: { name: string; count: number }[]
  recent: {
    id: number
    title: string
    typesetter: string | null
    publisher: string | null
    publishDate: string | null
    url: string | null
  }[]
  upcoming: Plan[]
  trend: { month: string; count: number }[]
  minePublished: number
  mineWaiting: number
  minePlanTotal: number
  minePlanDone: number
}

export interface LedgerMeta {
  people: string[]
  sources: string[]
  categories: string[]
}

export interface ArticleQuery {
  status?: string
  month?: string | null
  keyword?: string
  person?: string
  mine?: boolean
}

export interface PlanQuery {
  month?: string | null
  state?: string
  keyword?: string
  mine?: boolean
}

export interface EventQuery {
  keyword?: string
  mine?: boolean
}
