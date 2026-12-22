import type { DashboardOverviewVO, TrendVO } from '@/api/generated'
import { get } from '@/api/http'

/** 活动趋势（GET /api/dashboard/activity/trend） */
export function getActivityTrend(days?: string): Promise<Array<TrendVO>> {
  return get<Array<TrendVO>>('/dashboard/activity/trend', days === undefined ? undefined : { days })
}

/** 总览指标（GET /api/dashboard/overview） */
export function getOverview(): Promise<DashboardOverviewVO> {
  return get<DashboardOverviewVO>('/dashboard/overview')
}
