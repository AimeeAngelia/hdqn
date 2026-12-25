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
  publish_date: string | null
  plan_id: number | null
  plan_title?: string | null
  plan_date?: string | null
  remark: string | null
  created_at: string
  updated_at: string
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
  publish_date?: string | null
  remark?: string | null
  plan_id?: number | null
  force?: boolean
}

export interface Plan extends Owned {
  id: number
  planned_date: string
  title: string
  planned_typesetter: string | null
  category: string | null
  remark: string | null
  article_id: number | null
  source: 'manual' | 'import'
  created_at: string
  updated_at: string
  state: PlanState
  article_status: ArticleStatus | null
  article_url: string | null
  article_publisher: string | null
  article_typesetter: string | null
  article_publish_date: string | null
}

export interface PlanInput {
  planned_date: string
  title: string
  planned_typesetter?: string | null
  category?: string | null
  remark?: string | null
}

export interface LinkedPlan {
  id: number
  title: string
  planned_date: string
}

export interface EventItem extends Owned {
  id: number
  name: string
  event_date: string
  location: string | null
  chief: string | null
  host_camera: string | null
  side_camera: string | null
  copywriter: string | null
  typesetter: string | null
  editor: string | null
  duty: string | null
  remark: string | null
  created_at: string
  updated_at: string
}

export interface EventInput {
  name: string
  event_date: string
  location?: string | null
  chief?: string | null
  host_camera?: string | null
  side_camera?: string | null
  copywriter?: string | null
  typesetter?: string | null
  editor?: string | null
  duty?: string | null
  remark?: string | null
}

export interface ArticleSummary {
  published: number
  laid_out: number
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
  published_count: number
  total_published: number
  waiting: (Pick<Article, 'id' | 'title' | 'typesetter' | 'publisher' | 'updated_at'> & {
    owner_name: string | null
  })[]
  waiting_count: number
  draft_count: number
  plan_total: number
  plan_done: number
  plan_pending: number
  plan_overdue: number
  by_person: { name: string; count: number }[]
  recent: Pick<Article, 'id' | 'title' | 'typesetter' | 'publisher' | 'publish_date' | 'url'>[]
  upcoming: Plan[]
  trend: { month: string; count: number }[]
  mine_published: number
  mine_waiting: number
  mine_plan_total: number
  mine_plan_done: number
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
