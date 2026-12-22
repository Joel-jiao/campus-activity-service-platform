import type {
  CheckInCodeVO,
  CheckInInvalidRequest,
  CheckInQueryRequest,
  CheckInRequest,
  ManualCheckInRequest,
  Page_CheckInVO_,
} from '@/api/generated'
import { get, post } from '@/api/http'

/** 取活动签到码（GET /api/activityCheckIn/code） */
export function getCheckInCode(activityId?: string): Promise<CheckInCodeVO> {
  return get<CheckInCodeVO>('/activityCheckIn/code', activityId === undefined ? undefined : { activityId })
}

/** 扫码签到（POST /api/activityCheckIn/do） */
export function doCheckIn(body: CheckInRequest): Promise<boolean> {
  return post<boolean>('/activityCheckIn/do', body as unknown as Record<string, unknown>)
}

/** 标记签到无效（POST /api/activityCheckIn/invalid） */
export function invalidCheckIn(body: CheckInInvalidRequest): Promise<boolean> {
  return post<boolean>('/activityCheckIn/invalid', body as unknown as Record<string, unknown>)
}

/** 签到记录分页（POST /api/activityCheckIn/list/page/vo） */
export function listCheckInVOByPage(body: CheckInQueryRequest): Promise<Page_CheckInVO_> {
  return post<Page_CheckInVO_>('/activityCheckIn/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 手动签到（POST /api/activityCheckIn/manual） */
export function manualCheckIn(body: ManualCheckInRequest): Promise<boolean> {
  return post<boolean>('/activityCheckIn/manual', body as unknown as Record<string, unknown>)
}
