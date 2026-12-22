import type {
  DeleteRequest,
  IdRequest,
  NotificationQueryRequest,
  NotificationSendRequest,
  Page_NotificationVO_,
} from '@/api/generated'
import { get, post } from '@/api/http'

/** 删除通知（POST /api/notification/delete） */
export function deleteNotification(body: DeleteRequest): Promise<boolean> {
  return post<boolean>('/notification/delete', body as unknown as Record<string, unknown>)
}

/** 通知分页（POST /api/notification/list/page/vo） */
export function listNotificationVOByPage(body: NotificationQueryRequest): Promise<Page_NotificationVO_> {
  return post<Page_NotificationVO_>('/notification/list/page/vo', body as unknown as Record<string, unknown>)
}

/** 标记单条已读（POST /api/notification/read） */
export function readNotification(body: IdRequest): Promise<boolean> {
  return post<boolean>('/notification/read', body as unknown as Record<string, unknown>)
}

/** 全部标记已读（POST /api/notification/read/all） */
export function readAllNotifications(): Promise<number> {
  return post<number>('/notification/read/all')
}

/** 发送通知（POST /api/notification/send） */
export function sendNotifications(body: NotificationSendRequest): Promise<number> {
  return post<number>('/notification/send', body as unknown as Record<string, unknown>)
}

/** 未读通知数（GET /api/notification/unread/count） */
export function getUnreadCount(): Promise<string> {
  return get<string>('/notification/unread/count')
}
