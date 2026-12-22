import type {
  ActivityAddRequest,
  ActivityEditRequest,
  ActivityQueryRequest,
  ActivityStatisticsVO,
  ActivityVO,
  AuditRequest,
  DeleteRequest,
  IdRequest,
  Page_Activity_,
  Page_ActivityVO_,
} from '@/api/generated'
import { get, post } from '@/api/http'

/** 新增活动（POST /api/activity/add） */
export function addActivity(body: ActivityAddRequest): Promise<string> {
  return post<string>('/activity/add', body as unknown as Record<string, unknown>)
}

/** 编辑活动（POST /api/activity/edit） */
export function editActivity(body: ActivityEditRequest): Promise<boolean> {
  return post<boolean>('/activity/edit', body as unknown as Record<string, unknown>)
}

/** 逻辑删除活动（POST /api/activity/delete） */
export function deleteActivity(body: DeleteRequest): Promise<boolean> {
  return post<boolean>('/activity/delete', body as unknown as Record<string, unknown>)
}

/** 活动详情（GET /api/activity/get/vo） */
export function getActivityVO(id: string): Promise<ActivityVO> {
  return get<ActivityVO>('/activity/get/vo', { id })
}

/** 公开活动分页（POST /api/activity/list/page/vo） */
export function listPublicActivityVOByPage(body: ActivityQueryRequest): Promise<Page_ActivityVO_> {
  return post<Page_ActivityVO_>('/activity/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 我发起的活动分页（POST /api/activity/my/list/page/vo） */
export function listMyActivityVOByPage(body: ActivityQueryRequest): Promise<Page_ActivityVO_> {
  return post<Page_ActivityVO_>('/activity/my/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 管理员活动实体分页（POST /api/activity/admin/list/page） */
export function listAdminActivityByPage(body: ActivityQueryRequest): Promise<Page_Activity_> {
  return post<Page_Activity_>('/activity/admin/list/page', body as unknown as Record<string, unknown>)
}

/** 活动审核（POST /api/activity/audit） */
export function auditActivity(body: AuditRequest): Promise<boolean> {
  return post<boolean>('/activity/audit', body as unknown as Record<string, unknown>)
}

/** 取消活动（POST /api/activity/cancel） */
export function cancelActivity(body: IdRequest): Promise<boolean> {
  return post<boolean>('/activity/cancel', body as unknown as Record<string, unknown>)
}

/** 活动统计（GET /api/activity/statistics） */
export function getActivityStatistics(id: string): Promise<ActivityStatisticsVO> {
  return get<ActivityStatisticsVO>('/activity/statistics', { id })
}

/** 重算活动报名人数（POST /api/activity/recount） */
export function recountParticipants(body: IdRequest): Promise<number> {
  return post<number>('/activity/recount', body as unknown as Record<string, unknown>)
}
