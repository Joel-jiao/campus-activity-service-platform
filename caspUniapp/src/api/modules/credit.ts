import type {
  ActivityScoreQueryRequest,
  ActivityScoreVO,
  ComprehensiveQueryRequest,
  ComprehensiveScoreVO,
  CreditGrantRequest,
  CreditGrantResultVO,
  CreditQueryRequest,
  CreditSummaryVO,
  Page_ActivityScoreVO_,
  Page_ComprehensiveScoreVO_,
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

/** 我的综测成绩统计分页（POST /api/studentCredit/my/comprehensive/page/vo，CORE D-8） */
export function listMyComprehensiveScoreByPage(body: ComprehensiveQueryRequest): Promise<Page_ComprehensiveScoreVO_> {
  return post<Page_ComprehensiveScoreVO_>(
    '/studentCredit/my/comprehensive/page/vo',
    body as unknown as Record<string, unknown>,
  )
}

/** 我的活动分数统计分页（POST /api/studentCredit/my/activityScore/page/vo，CORE D-9） */
export function listMyActivityScoreByPage(body: ActivityScoreQueryRequest): Promise<Page_ActivityScoreVO_> {
  return post<Page_ActivityScoreVO_>(
    '/studentCredit/my/activityScore/page/vo',
    body as unknown as Record<string, unknown>,
  )
}
