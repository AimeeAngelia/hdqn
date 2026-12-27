import { ApiError, qs, request } from './http'
import type { ApiResponse, PageResponse } from '../types/common'
import type {
  WeeklyActivity,
  WeeklyActivityInput,
  WeeklyActivityQuery,
  WeeklyBatchImportResult,
  WeeklyDashboard,
  WeeklyExportQuery,
  WeeklyFileView,
  WeeklyIssue,
  WeeklyIssueInput,
  WeeklyIssueStatus,
} from '../types/weekly'

export const weeklyApi = {
  dashboard: (issueId?: number) =>
    request<WeeklyDashboard>(`/weekly/dashboard${issueId ? `?issueId=${issueId}` : ''}`),

  listIssues: () => request<WeeklyIssue[]>('/weekly/issues'),
  activeIssue: () => request<WeeklyIssue | null>('/weekly/issues/active'),
  createIssue: (input: WeeklyIssueInput) =>
    request<WeeklyIssue>('/weekly/issues', { method: 'POST', body: input }),
  updateIssue: (id: number, input: Partial<WeeklyIssueInput>) =>
    request<WeeklyIssue>(`/weekly/issues/${id}`, { method: 'PUT', body: input }),
  updateIssueStatus: (id: number, status: WeeklyIssueStatus) =>
    request<WeeklyIssue>(`/weekly/issues/${id}/status`, { method: 'POST', body: { status } }),
  deleteIssue: (id: number) =>
    request<void>(`/weekly/issues/${id}`, { method: 'DELETE' }),

  listActivities: (query: WeeklyActivityQuery = {}) => {
    const q = qs(query as Record<string, unknown>)
    return request<PageResponse<WeeklyActivity>>(`/weekly/activities${q ? `?${q}` : ''}`)
  },
  getActivity: (id: number) => request<WeeklyActivity>(`/weekly/activities/${id}`),
  createActivity: (input: WeeklyActivityInput) =>
    request<WeeklyActivity>('/weekly/activities', { method: 'POST', body: input }),
  updateActivity: (id: number, input: WeeklyActivityInput) =>
    request<WeeklyActivity>(`/weekly/activities/${id}`, { method: 'PUT', body: input }),
  deleteActivity: (id: number) =>
    request<void>(`/weekly/activities/${id}`, { method: 'DELETE' }),
  reviewActivity: (id: number, action: 'approve' | 'reject', reviewComment?: string) =>
    request<WeeklyActivity>(`/weekly/activities/${id}/review`, {
      method: 'POST',
      body: { action, reviewComment },
    }),
  reorderActivities: (issueId: number, orderedIds: number[]) =>
    request<void>('/weekly/activities/reorder', {
      method: 'POST',
      body: { issueId, orderedIds },
    }),
  exportQuery: (query: WeeklyExportQuery) =>
    request<WeeklyActivity[]>('/weekly/activities/export-query', {
      method: 'POST',
      body: query,
    }),
  batchImport: (issueId: number, items: WeeklyActivityInput[]) =>
    request<WeeklyBatchImportResult>('/weekly/activities/import', {
      method: 'POST',
      body: { issueId, items },
    }),

  uploadFile: async (file: File): Promise<WeeklyFileView> => {
    const formData = new FormData()
    formData.append('file', file)
    const response = await fetch('/api/v1/weekly/files', {
      method: 'POST',
      credentials: 'same-origin',
      body: formData,
    })
    const text = await response.text()
    let payload: ApiResponse<WeeklyFileView> | null = null
    if (text) {
      try {
        payload = JSON.parse(text) as ApiResponse<WeeklyFileView>
      } catch {
        payload = null
      }
    }
    if (response.status === 401) {
      window.dispatchEvent(new Event('auth:expired'))
      throw new ApiError(401, payload?.message || '登录已过期，请重新登录')
    }
    if (!response.ok || (payload && payload.code !== 0)) {
      throw new ApiError(response.status, payload?.message || `上传失败（${response.status}）`)
    }
    return (payload as ApiResponse<WeeklyFileView>).data
  },
}
