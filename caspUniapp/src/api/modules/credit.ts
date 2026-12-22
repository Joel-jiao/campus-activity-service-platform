import type {
  CreditGrantRequest,
  CreditGrantResultVO,
  CreditQueryRequest,
  CreditSummaryVO,
  Page_CreditVO_,
} from '@/api/generated'
import { get, post, requestBinary, type BinaryResponse } from '@/api/http'

/** 学分记录导出（POST /api/studentCredit/export；返回原始二进制，分端落盘留 F4） */
export function exportCredit(body: CreditQueryRequest): Promise<BinaryResponse> {
  return requestBinary('/studentCredit/export', 'POST', body as unknown as Record<string, unknown>)
}

/** 授予学分（POST /api/studentCredit/grant） */
export function grantCredit(body: CreditGrantRequest): Promise<CreditGrantResultVO> {
  return post<CreditGrantResultVO>('/studentCredit/grant', body as unknown as Record<string, unknown>)
}

/** 学分记录分页（POST /api/studentCredit/list/page/vo） */
export function listCreditVOByPage(body: CreditQueryRequest): Promise<Page_CreditVO_> {
  return post<Page_CreditVO_>('/studentCredit/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 我的学分记录分页（POST /api/studentCredit/my/list/page/vo） */
export function listMyCreditVOByPage(body: CreditQueryRequest): Promise<Page_CreditVO_> {
  return post<Page_CreditVO_>('/studentCredit/my/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 我的学分汇总（GET /api/studentCredit/my/summary） */
export function getMySummary(): Promise<CreditSummaryVO> {
  return get<CreditSummaryVO>('/studentCredit/my/summary')
}
