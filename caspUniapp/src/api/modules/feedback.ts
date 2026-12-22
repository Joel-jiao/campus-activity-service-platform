import type { DeleteRequest, FeedbackAddRequest, FeedbackPageVO, FeedbackQueryRequest, Page_FeedbackVO_ } from '@/api/generated'
import { post } from '@/api/http'

/** 提交/覆写活动评价（POST /api/activityFeedback/add） */
export function addFeedback(body: FeedbackAddRequest): Promise<string> {
  return post<string>('/activityFeedback/add', body as unknown as Record<string, unknown>)
}

/** 我的评价分页（POST /api/activityFeedback/my/list/page/vo） */
export function listMyFeedbackVOByPage(body: FeedbackQueryRequest): Promise<Page_FeedbackVO_> {
  return post<Page_FeedbackVO_>('/activityFeedback/my/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 公开活动评价分页（含均分/总数/五档分布；POST /api/activityFeedback/list/page/vo） */
export function listFeedbackVOByPage(body: FeedbackQueryRequest): Promise<FeedbackPageVO> {
  return post<FeedbackPageVO>('/activityFeedback/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 删除评价（POST /api/activityFeedback/delete） */
export function deleteFeedback(body: DeleteRequest): Promise<boolean> {
  return post<boolean>('/activityFeedback/delete', body as unknown as Record<string, unknown>)
}
