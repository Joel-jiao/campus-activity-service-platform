import type { OperationLogQueryRequest, Page_OperationLog_ } from '@/api/generated'
import { post } from '@/api/http'

/** 操作日志分页（POST /api/operationLog/list/page） */
export function listOperationLogByPage(body: OperationLogQueryRequest): Promise<Page_OperationLog_> {
  return post<Page_OperationLog_>('/operationLog/list/page', body as unknown as Record<string, unknown>)
}
