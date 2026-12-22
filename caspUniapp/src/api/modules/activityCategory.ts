import type {
  ActivityCategoryVO,
  CategoryAddRequest,
  CategoryQueryRequest,
  CategoryUpdateRequest,
  DeleteRequest,
  Page_ActivityCategory_,
} from '@/api/generated'
import { get, post } from '@/api/http'

/** 新增活动分类（POST /api/activityCategory/add） */
export function addCategory(body: CategoryAddRequest): Promise<string> {
  return post<string>('/activityCategory/add', body as unknown as Record<string, unknown>)
}

/** 逻辑删除活动分类（POST /api/activityCategory/delete） */
export function deleteCategory(body: DeleteRequest): Promise<boolean> {
  return post<boolean>('/activityCategory/delete', body as unknown as Record<string, unknown>)
}

/** 活动分类全量列表（GET /api/activityCategory/list） */
export function listCategory(): Promise<Array<ActivityCategoryVO>> {
  return get<Array<ActivityCategoryVO>>('/activityCategory/list')
}

/** 活动分类分页（POST /api/activityCategory/list/page） */
export function listCategoryByPage(body: CategoryQueryRequest): Promise<Page_ActivityCategory_> {
  return post<Page_ActivityCategory_>('/activityCategory/list/page', body as unknown as Record<string, unknown>)
}

/** 更新活动分类（POST /api/activityCategory/update） */
export function updateCategory(body: CategoryUpdateRequest): Promise<boolean> {
  return post<boolean>('/activityCategory/update', body as unknown as Record<string, unknown>)
}
