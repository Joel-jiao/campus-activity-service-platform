import type { AuditRequest, IdRequest, Page_SignUpVO_, SignUpAddRequest, SignUpQueryRequest } from '@/api/generated'
import { post, requestBinary, type BinaryResponse } from '@/api/http'

/** 报名活动（POST /api/activitySignUp/add） */
export function addSignUp(body: SignUpAddRequest): Promise<string> {
  return post<string>('/activitySignUp/add', body as unknown as Record<string, unknown>)
}

/** 报名审核（POST /api/activitySignUp/audit） */
export function auditSignUp(body: AuditRequest): Promise<boolean> {
  return post<boolean>('/activitySignUp/audit', body as unknown as Record<string, unknown>)
}

/** 取消报名（POST /api/activitySignUp/cancel） */
export function cancelSignUp(body: IdRequest): Promise<boolean> {
  return post<boolean>('/activitySignUp/cancel', body as unknown as Record<string, unknown>)
}

/** 报名名单导出（POST /api/activitySignUp/export；返回原始二进制，分端落盘留 F4） */
export function exportSignUp(body: SignUpQueryRequest): Promise<BinaryResponse> {
  return requestBinary('/activitySignUp/export', 'POST', body as unknown as Record<string, unknown>)
}

/** 活动报名分页（POST /api/activitySignUp/list/page/vo） */
export function listActivitySignUpVOByPage(body: SignUpQueryRequest): Promise<Page_SignUpVO_> {
  return post<Page_SignUpVO_>('/activitySignUp/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 我的报名分页（POST /api/activitySignUp/my/list/page/vo） */
export function listMySignUpVOByPage(body: SignUpQueryRequest): Promise<Page_SignUpVO_> {
  return post<Page_SignUpVO_>('/activitySignUp/my/list/page/vo', body as unknown as Record<string, unknown>)
}
